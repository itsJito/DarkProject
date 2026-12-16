#include "world/voxel_world.h"

#include <algorithm>
#include <cstring>
#include <thread>

namespace astratto {

BlockTable::BlockTable() { std::memset(defs, 0, sizeof(defs)); }

void BlockTable::set(const astratto_block_def* d, uint32_t count) {
    std::memset(defs, 0, sizeof(defs));
    if (d == nullptr) return;
    if (count > 256) count = 256;
    std::memcpy(defs, d, sizeof(astratto_block_def) * count);
}

VoxelWorld::VoxelWorld(const BlockTable* table) : table_(table) {}

bool VoxelWorld::create(uint32_t sx, uint32_t sy, uint32_t sz, uint32_t belowFloor, const uint8_t* cells, uint64_t cellBytes, const uint8_t* light, uint64_t lightBytes) {
    // the path search packs a cell into 32 bits: eleven for x, eleven for z, nine for y (0.4.0: ShadowVeil is 1,072 a side)
    if (sx == 0 || sy == 0 || sz == 0 || sx > 2048 || sz > 2048 || sy > 511 || belowFloor > 255) return false;
    // a cell's index is 32 bits wherever the light fill and the meshers keep one
    if (static_cast<uint64_t>(sx) * sy * sz >= (1ull << 32)) return false;
    const uint64_t need = static_cast<uint64_t>(sx) * sy * sz;
    if ((cells != nullptr && cellBytes != need) || (light != nullptr && lightBytes != need)) return false;
    sx_ = static_cast<int>(sx); sy_ = static_cast<int>(sy); sz_ = static_cast<int>(sz);
    belowFloor_ = static_cast<int>(belowFloor);
    if (cells) blocks_.assign(cells, cells + need); else blocks_.assign(need, 0);
    if (light) light_.assign(light, light + need); else light_.assign(need, 0);
    pristine_.clear();
    sealed_.clear();
    navVersion_++;
    dirty_.assign(static_cast<size_t>(columnsX()) * columnsZ(), 1);
    columnVersion_.assign(dirty_.size(), 1);navColumns_.assign(dirty_.size(),1);
    return true;
}

bool VoxelWorld::setRaw(int x, int y, int z, int id) {
    if (!inBounds(x, y, z)) return false;
    const size_t i = index(x, y, z);
    const int old = blocks_[i];
    id &= 0xFF;
    if (old == id) return false;
    blocks_[i] = static_cast<uint8_t>(id);
    noteEdit(x, y, z, x, y, z);
    const uint32_t a = table_->defs[old].flags, b = table_->defs[id].flags;
    const bool nav = ((a ^ b) & (ASTRATTO_BLOCK_SOLID | ASTRATTO_BLOCK_DOOR | ASTRATTO_BLOCK_HAZARD | ASTRATTO_BLOCK_LIQUID | ASTRATTO_BLOCK_CLIMB | ASTRATTO_BLOCK_STEP)) != 0;
    if (nav) {navVersion_++;touchNavColumn(x,z);}
    return nav;
}

bool VoxelWorld::set(int x, int y, int z, int id) {
    if (!inBounds(x, y, z)) return false;
    const int old = blocks_[index(x, y, z)];
    id &= 0xFF;
    if (old == id) return false;
    const bool nav = setRaw(x, y, z, id);
    const astratto_block_def &a = table_->defs[old], &b = table_->defs[id];
    // the mesh only changes when something the mesher draws changed (door leaves are drawn as entities by the game)
    const bool aSkip = (a.flags & ASTRATTO_BLOCK_DOOR) != 0 || old == 0, bSkip = (b.flags & ASTRATTO_BLOCK_DOOR) != 0 || id == 0;
    if (!aSkip || !bSkip) markDirty(x, z);
    // (0.2.3, rpg stutter) a door swinging (door <-> open way, or one door for another) keeps the light it was built with:
    // a 31 x 31 full-height relight for every cell of every door that moved was a frame-sized hitch in a busy town
    const bool aDoor = (a.flags & ASTRATTO_BLOCK_DOOR) != 0, bDoor = (b.flags & ASTRATTO_BLOCK_DOOR) != 0;
    const bool swing = (aDoor && (bDoor || id == 0)) || (bDoor && old == 0);
    if (!swing && (a.emission != b.emission || ((a.flags ^ b.flags) & (ASTRATTO_BLOCK_OPAQUE | ASTRATTO_BLOCK_LIGHT_PASS)) != 0)) {
        // (game 0.5.0, gamefixes: long load times - 2,000 herbs planted at the start were relit one by one, 5.6 s) a
        // see-through cell that gives no light, set on solid ground (a plant on the earth, a sapling, a sign), changes the
        // light of nothing but itself: what comes down to it from above, dimmed or not by it - set at once, no relight
        const bool seeThrough = a.emission == b.emission && ((a.flags ^ b.flags) & ASTRATTO_BLOCK_OPAQUE) == 0 && (b.flags & ASTRATTO_BLOCK_OPAQUE) == 0;
        if (seeThrough && !light_.empty() && y > 0 && blocksLight(blocks_[index(x, y - 1, z)]) && (y + 1 >= sy_ || !blocksLight(blocks_[index(x, y + 1, z)]))) {
            const size_t i = index(x, y, z);
            const int above = y + 1 < sy_ ? (light_[index(x, y + 1, z)] >> 4) & 15 : 15;
            const int sky = (b.flags & ASTRATTO_BLOCK_SKY_DIM) && id != 0 ? std::max(0, above - 2) : above;
            light_[i] = static_cast<uint8_t>((sky << 4) | (light_[i] & 15));
            lightVersion_++;
        } else if (deferLight_) noteLightTile(x, z); else lightBox(x - 15, z - 15, x + 15, z + 15, true);
    }
    return nav;
}

void VoxelWorld::noteLightTile(int x, int z) {
    if (lightEdits_.size() < 34) { lightEdits_.push_back(x); lightEdits_.push_back(z); }
    const int cx = x >> 4, cz = z >> 4, nx = columnsX(), nz = columnsZ();
    if (cx < 0 || cz < 0 || cx >= nx || cz >= nz) return;
    if (lightTiles_.size() != static_cast<size_t>(nx) * nz) lightTiles_.assign(static_cast<size_t>(nx) * nz, 0);
    const int t = cz * nx + cx;
    if (lightTiles_[t]) return;
    lightTiles_[t] = 1;
    lightTileList_.push_back(t);
}

void VoxelWorld::flushLight() {
    deferLight_ = false;
    if (lightTileList_.empty()) return;
    // a handful of edits (a frame of play): each its own box, as when lit at once
    if (lightEdits_.size() <= 32) {
        for (size_t k = 0; k + 1 < lightEdits_.size(); k += 2) lightBox(lightEdits_[k] - 15, lightEdits_[k + 1] - 15, lightEdits_[k] + 15, lightEdits_[k + 1] + 15, true);
        for (int t : lightTileList_) lightTiles_[t] = 0;
        lightTileList_.clear(); lightEdits_.clear();
        return;
    }
    lightEdits_.clear();
    // the marked tiles gathered into blocks of 16 x 16 tiles (256 cells a side): each block with a marked tile relit
    // once as one box with the fifteen cells round it - a box that large is lit across the cores, and the margins
    // overlap little (a box per tile, 46 cells a side for 16 of its own, did the work eight times over)
    const int nx = columnsX(), nz = columnsZ(), B = 16, bx = (nx + B - 1) / B, bz = (nz + B - 1) / B;
    std::vector<uint8_t> blocksMarked(static_cast<size_t>(bx) * bz, 0);
    std::vector<int> tx0(blocksMarked.size(), 1 << 30), tz0(blocksMarked.size(), 1 << 30), tx1(blocksMarked.size(), -1), tz1(blocksMarked.size(), -1);
    for (int t : lightTileList_) {
        const int cx = t % nx, cz = t / nx, k = (cz / B) * bx + cx / B;
        blocksMarked[k] = 1;
        tx0[k] = std::min(tx0[k], cx); tx1[k] = std::max(tx1[k], cx); tz0[k] = std::min(tz0[k], cz); tz1[k] = std::max(tz1[k], cz);
        lightTiles_[t] = 0;
    }
    lightTileList_.clear();
    (void)nz;
    for (size_t k = 0; k < blocksMarked.size(); k++) {
        if (!blocksMarked[k]) continue;
        // only as much of the block as its marked tiles span
        lightBox(tx0[k] * 16 - 15, tz0[k] * 16 - 15, tx1[k] * 16 + 30, tz1[k] * 16 + 30, true);
    }
}

void VoxelWorld::fill(int x0, int y0, int z0, int x1, int y1, int z1, int id) {
    x0 = std::max(0, x0); y0 = std::max(0, y0); z0 = std::max(0, z0);
    x1 = std::min(sx_ - 1, x1); y1 = std::min(sy_ - 1, y1); z1 = std::min(sz_ - 1, z1);
    if (x0 > x1 || y0 > y1 || z0 > z1) return;
    bool nav = false;
    for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
        const size_t base = index(x, 0, z);bool columnNav=false;
        for (int y = y0; y <= y1; y++) {
            const int old = blocks_[base + y];
            if (old == (id & 0xFF)) continue;
            columnNav |= ((table_->defs[old].flags ^ table_->defs[id & 0xFF].flags) & (ASTRATTO_BLOCK_SOLID | ASTRATTO_BLOCK_DOOR | ASTRATTO_BLOCK_HAZARD | ASTRATTO_BLOCK_LIQUID | ASTRATTO_BLOCK_CLIMB | ASTRATTO_BLOCK_STEP)) != 0;
            blocks_[base + y] = static_cast<uint8_t>(id);
        }
        if(columnNav){touchNavColumn(x,z);nav=true;}
    }
    noteEdit(x0, y0, z0, x1, y1, z1);
    if (nav) navVersion_++;
}

bool VoxelWorld::setColumn(int x, int z, const uint8_t* cells) {
    if (x < 0 || z < 0 || x >= sx_ || z >= sz_) return false;
    uint8_t* col = blocks_.data() + index(x, 0, z);
    bool nav = false;
    for (int y = 0; y < sy_; y++) {
        if (col[y] == cells[y]) continue;
        nav |= ((table_->defs[col[y]].flags ^ table_->defs[cells[y]].flags) & (ASTRATTO_BLOCK_SOLID | ASTRATTO_BLOCK_DOOR | ASTRATTO_BLOCK_HAZARD | ASTRATTO_BLOCK_LIQUID | ASTRATTO_BLOCK_CLIMB | ASTRATTO_BLOCK_STEP)) != 0;
        col[y] = cells[y];
    }
    noteEdit(x, 0, z, x, sy_ - 1, z);
    if (nav){navVersion_++;touchNavColumn(x,z);}
    return true;
}

void VoxelWorld::clear() {
    std::fill(blocks_.begin(), blocks_.end(), uint8_t{0});
    std::fill(light_.begin(), light_.end(), uint8_t{0});
    sealed_.clear();
    noteWholeEdit(); navTouched(); lightVersion_++;
    markAllDirty();
}

bool VoxelWorld::restorePristine() {
    if (pristine_.size() != blocks_.size()) return false;
    std::memcpy(blocks_.data(), pristine_.data(), blocks_.size());
    noteWholeEdit();
    navVersion_ += 99;navTouched();
    markAllDirty();
    return true;
}

void VoxelWorld::seal(int x, int y, int z, bool sealed) {
    const uint64_t k = key(x, y, z);
    const bool changed = sealed ? sealed_.insert(k).second : sealed_.erase(k) != 0;
    if (changed){navVersion_++;touchNavColumn(x,z);}
}

// ------------------------------------------------------------------ dirty columns
void VoxelWorld::markColumn(int cx, int cz) {
    if (cx < 0 || cz < 0 || cx >= columnsX() || cz >= columnsZ()) return;
    const size_t c = static_cast<size_t>(cx) * columnsZ() + cz;
    columnVersion_[c]++;
    dirty_[c] = 1;
}

void VoxelWorld::markDirty(int x, int z) {
    const int cx = x >> 4, cz = z >> 4;
    markColumn(cx, cz);
    if ((x & 15) == 0) markColumn(cx - 1, cz);
    if ((x & 15) == 15) markColumn(cx + 1, cz);
    if ((z & 15) == 0) markColumn(cx, cz - 1);
    if ((z & 15) == 15) markColumn(cx, cz + 1);
}

void VoxelWorld::markRegionDirty(int x0, int z0, int x1, int z1) {
    for (int cx = std::max(0, (x0 >> 4) - 1); cx <= std::min(columnsX() - 1, (x1 >> 4) + 1); cx++)
        for (int cz = std::max(0, (z0 >> 4) - 1); cz <= std::min(columnsZ() - 1, (z1 >> 4) + 1); cz++) markColumn(cx, cz);
}

void VoxelWorld::markAllDirty() { for (int cx = 0; cx < columnsX(); cx++) for (int cz = 0; cz < columnsZ(); cz++) markColumn(cx, cz); }

void VoxelWorld::takeDirty(std::vector<int>& out) {
    out.clear();
    for (size_t c = 0; c < dirty_.size(); c++) if (dirty_[c]) { dirty_[c] = 0; out.push_back(static_cast<int>(c)); }
}

uint32_t VoxelWorld::columnVersion(int cx, int cz) const {
    if (cx < 0 || cz < 0 || cx >= columnsX() || cz >= columnsZ()) return 0;
    return columnVersion_[static_cast<size_t>(cx) * columnsZ() + cz];
}

// ------------------------------------------------------------------ light
// Two channels - daylight from above and light from emitting blocks - each fifteen levels, losing one a cell as they
// spread. The same flood fill the game ran in Java (world.Lighting until 2.0): a sky pass down every column, seeds
// where a lit cell borders a darker open one, the ring round a box when only the box is relit, then the fill.
void VoxelWorld::lightAll() { lightBox(0, 0, sx_ - 1, sz_ - 1, false); }

void VoxelWorld::lightFill(uint8_t v) { std::fill(light_.begin(), light_.end(), v); lightVersion_++; }

void VoxelWorld::push(uint32_t i) {
    if (queue_.size() == queue_.capacity() && head_ > 0 && head_ * 2 >= queue_.size()) {
        queue_.erase(queue_.begin(), queue_.begin() + static_cast<std::ptrdiff_t>(head_));
        head_ = 0;
    }
    queue_.push_back(i);
}

bool VoxelWorld::dim(uint32_t ni, int s) const {
    if (blocksLight(blocks_[ni])) return false;
    return ((light_[ni] >> 4) & 15) < s - 1;
}

void VoxelWorld::spread(uint32_t ni, int s, int b) {
    if (blocksLight(blocks_[ni])) return;
    const int v = light_[ni];
    const int ns = (v >> 4) & 15, nb = v & 15;
    const int ts = std::max(ns, s - 1), tb = std::max(nb, b - 1);
    if (ts != ns || tb != nb) {
        light_[ni] = static_cast<uint8_t>((ts << 4) | tb);
        push(ni);
    }
}

void VoxelWorld::lightBox(int x0, int z0, int x1, int z1, bool seedBorder) {
    if (!loaded()) return;
    x0 = std::max(0, x0); z0 = std::max(0, z0); x1 = std::min(sx_ - 1, x1); z1 = std::min(sz_ - 1, z1);
    if (x0 > x1 || z0 > z1) return;
    const uint32_t H = static_cast<uint32_t>(sy_), D = static_cast<uint32_t>(sz_), XS = D * H;
    uint8_t* bl = blocks_.data();
    uint8_t* li = light_.data();
    queue_.clear(); head_ = 0;
    if (queue_.capacity() < (1u << 20)) queue_.reserve(1u << 20);
    // (0.4.0, optimisation: ShadowVeil's 230 million cells) the two passes over the columns - each column's own work,
    // reading at most its neighbours' light from the first pass in the second - split by slices of x across the cores
    // for a large box; what each slice found is queued in slice order, so the fill that follows is the same every time
    const int width = x1 - x0 + 1;
    const unsigned hw = std::max(1u, std::min(8u, std::thread::hardware_concurrency()));
    const unsigned slices = static_cast<long long>(width) * (z1 - z0 + 1) >= (1 << 16) ? std::min<unsigned>(hw, static_cast<unsigned>(width)) : 1u;
    std::vector<std::vector<uint32_t>> found(slices);
    auto run = [&](auto&& body) {
        if (slices <= 1) { body(0u, x0, x1); return; }
        std::vector<std::thread> threads;
        for (unsigned k = 0; k < slices; k++) {
            const int a = x0 + static_cast<int>(static_cast<long long>(width) * k / slices), b = x0 + static_cast<int>(static_cast<long long>(width) * (k + 1) / slices) - 1;
            threads.emplace_back([&, k, a, b] { body(k, a, b); });
        }
        for (auto& t : threads) t.join();
    };
    // 1) column sky pass + emitters
    run([&](unsigned k, int xa, int xb) {
        for (int x = xa; x <= xb; x++) for (int z = z0; z <= z1; z++) {
            const uint32_t base = (static_cast<uint32_t>(x) * D + static_cast<uint32_t>(z)) * H;
            int sky = 15;
            for (int y = sy_ - 1; y >= 0; y--) {
                const int id = bl[base + y];
                const astratto_block_def& d = table_->defs[id];
                if (d.flags & ASTRATTO_BLOCK_OPAQUE) sky = 0;
                else if (sky > 0 && id != 0 && (d.flags & ASTRATTO_BLOCK_SKY_DIM)) sky = std::max(0, sky - 2);
                const int em = d.emission & 15;
                li[base + y] = static_cast<uint8_t>((sky << 4) | em);
                if (em > 0) found[k].push_back(base + y);
            }
        }
    });
    for (auto& f : found) { for (uint32_t i : f) push(i); f.clear(); }
    // 2) seed cells adjacent to darker non-opaque neighbours
    run([&](unsigned k, int xa, int xb) {
        for (int x = xa; x <= xb; x++) for (int z = z0; z <= z1; z++) {
            const uint32_t base = (static_cast<uint32_t>(x) * D + static_cast<uint32_t>(z)) * H;
            for (int y = 0; y < sy_; y++) {
                const int s = (li[base + y] >> 4) & 15;
                if (s < 2) continue;
                bool edge = false;
                if (x > 0) edge |= dim(base - XS + y, s);
                if (x < sx_ - 1) edge |= dim(base + XS + y, s);
                if (z > 0) edge |= dim(base - H + y, s);
                if (z < sz_ - 1) edge |= dim(base + H + y, s);
                if (y > 0 && s < 15) edge |= dim(base + y - 1, s);
                if (edge) found[k].push_back(base + y);
            }
        }
    });
    for (auto& f : found) for (uint32_t i : f) push(i);
    // 3) border ring: existing light flows inward
    if (seedBorder) {
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) {
            if (x >= x0 && x <= x1 && z >= z0 && z <= z1) continue;
            if (x < 0 || z < 0 || x >= sx_ || z >= sz_) continue;
            const uint32_t base = (static_cast<uint32_t>(x) * D + static_cast<uint32_t>(z)) * H;
            for (int y = 0; y < sy_; y++) if (li[base + y] != 0) push(base + y);
        }
    }
    // 4) flood fill
    const int bx0 = seedBorder ? x0 : 0, bx1 = seedBorder ? x1 : sx_ - 1, bz0 = seedBorder ? z0 : 0, bz1 = seedBorder ? z1 : sz_ - 1;
    while (head_ < queue_.size()) {
        const uint32_t i = queue_[head_++];
        const int v = li[i];
        const int s = (v >> 4) & 15, b = v & 15;
        if (s <= 1 && b <= 1) continue;
        const int y = static_cast<int>(i % H);
        const uint32_t col = i / H;
        const int z = static_cast<int>(col % D), x = static_cast<int>(col / D);
        if (x > bx0) spread(i - XS, s, b);
        if (x < bx1) spread(i + XS, s, b);
        if (z > bz0) spread(i - H, s, b);
        if (z < bz1) spread(i + H, s, b);
        if (y > 0) spread(i - 1, s, b);
        if (y < sy_ - 1) spread(i + 1, s, b);
    }
    litCells_ += static_cast<uint64_t>(x1 - x0 + 1) * static_cast<uint64_t>(z1 - z0 + 1) * H;
    queue_.clear(); head_ = 0;
    lightVersion_++;
    // the light of a box is drawn with its columns: they are meshed again
    markRegionDirty(x0, z0, x1, z1);
}

}  // namespace astratto
