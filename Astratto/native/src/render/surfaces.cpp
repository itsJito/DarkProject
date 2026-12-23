// Indexed, textured scene surfaces. A frame can include these, voxel columns,
// instances and articulated models in the same depth and lighting passes.
#include "render/renderer.h"
#include <algorithm>
#include <cmath>
#include <cstring>

namespace astratto {
using namespace gl;

bool Renderer::surfacePrograms() {
    if (surfaceG_.id() && surfaceS_.id() && surfaceWater_.id()) return true;
    // Lazy by design: older clients never need the extra programs.
    const auto vs = sources_.find("surface.vert");
    if (vs == sources_.end()) { error_ = "missing surface.vert"; return false; }
    auto compile = [&](Program& shader, const char* name) {
        if (shader.id()) return true;
        const auto fs = sources_.find(name);
        if (fs == sources_.end()) { error_ = std::string("missing ") + name; return false; }
        if (shader.build(g_, vs->second, fs->second, error_)) return true;
        error_ = std::string("surface.vert + ") + name + ": " + error_;
        return false;
    };
    return compile(surfaceG_, "surface_gbuffer.frag") && compile(surfaceS_, "surface_shadow.frag")
        && compile(surfaceWater_, "surface_water.frag");
}

int32_t Renderer::surface(const astratto_surface_desc& d, uint32_t* out) {
    if (d.kind > ASTRATTO_SURFACE_UV || !d.vertices || !d.indices || d.vertex_count < 3 || d.vertex_count > 16777216
        || d.index_count < 3 || d.index_count > 100663296 || d.index_count % 3) {
        error_ = "invalid indexed surface counts or format"; return ASTRATTO_ERR_ARGUMENT;
    }
    for (uint32_t i = 0; i < d.index_count; ++i) {
        if (d.indices[i] >= d.vertex_count) { error_ = "surface index outside vertex buffer"; return ASTRATTO_ERR_ARGUMENT; }
    }
    Surface surface{};
    auto& m = surface.gpu;
    m.kind = d.kind;
    m.verts = d.index_count;
    m.minX = m.minZ = surface.minY = 1e30f;
    m.maxX = m.maxZ = surface.maxY = -1e30f;
    for (uint32_t i = 0; i < d.vertex_count; ++i) {
        const float* p = d.vertices + i * 10;
        for (int k = 0; k < 10; k++) if (!std::isfinite(p[k])) {
            error_ = "non-finite surface vertex"; return ASTRATTO_ERR_ARGUMENT;
        }
        m.minX = std::min(m.minX, p[0]); m.maxX = std::max(m.maxX, p[0]);
        surface.minY = std::min(surface.minY, p[1]); surface.maxY = std::max(surface.maxY, p[1]);
        m.minZ = std::min(m.minZ, p[2]); m.maxZ = std::max(m.maxZ, p[2]);
    }
    if (!surfacePrograms()) return ASTRATTO_ERR_INTERNAL;
    g_.GenVertexArrays(1, &m.vao);
    g_.BindVertexArray(m.vao);
    g_.GenBuffers(1, &m.vbo);
    g_.BindBuffer(ARRAY_BUFFER, m.vbo);
    g_.BufferData(ARRAY_BUFFER, static_cast<GLsizeiptr>(d.vertex_count) * 40, d.vertices, STATIC_DRAW);
    g_.GenBuffers(1, &m.ibo);
    g_.BindBuffer(ELEMENT_ARRAY_BUFFER, m.ibo);
    g_.BufferData(ELEMENT_ARRAY_BUFFER, static_cast<GLsizeiptr>(d.index_count) * 4, d.indices, STATIC_DRAW);
    for (GLuint i = 0; i < 3; ++i) {
        g_.VertexAttribPointer(i, i == 2 ? 4 : 3, FLOAT, FALSE_, 40, reinterpret_cast<const void*>(static_cast<uintptr_t>(i) * 12));
        g_.EnableVertexAttribArray(i);
    }
    g_.BindVertexArray(0);
    g_.BindBuffer(ARRAY_BUFFER, 0);
    const uint32_t id = nextMesh_++;
    surfaces_[id] = surface;
    *out = id;
    return ASTRATTO_OK;
}

bool Renderer::readSurfaces(const uint8_t* data, uint32_t bytes) {
    if (bytes < sizeof fields_ || fields_.tint) { error_ = "short or repeated surface record"; return false; }
    std::memcpy(&fields_, data, sizeof fields_);
    if (fields_.count > (bytes - sizeof fields_) / sizeof(uint32_t)) { error_ = "short surface list"; return false; }
    for (uint32_t id : {fields_.tint, fields_.material, fields_.shore, fields_.detail}) {
        auto it = textures_.find(id);
        if (it == textures_.end() || it->second.target != TEXTURE_2D) { error_ = "bad surface texture"; return false; }
    }
    for (uint32_t i = 0; i < fields_.count; ++i) {
        uint32_t id;
        std::memcpy(&id, data + sizeof fields_ + i * sizeof id, sizeof id);
        auto it = surfaces_.find(id);
        if (it == surfaces_.end()) { error_ = "bad surface handle"; return false; }
        auto& list = it->second.gpu.kind == ASTRATTO_SURFACE_WATER ? waterSurfaces_ : solidSurfaces_;
        list.push_back(&it->second);
    }
    return true;
}

void Renderer::drawSurfaces(Program& p, const Mat4& transform, const Frustum& fr, bool shadow, bool water) {
    p.use();
    p.mat4("uPV", transform.m);
    if (!shadow) {
        skyUniforms(p);
        p.f3("uCam", cam_.x, cam_.y, cam_.z);
        p.f4("uField", fields_.field[0], fields_.field[1], fields_.field[2], fields_.field[3]);
        p.i1("uMode", static_cast<int>(fields_.flags));
        p.tex("uDetail", 0, TEXTURE_2D, textures_.at(fields_.detail).id);
        if (water) {
            p.tex("uScene", 1, TEXTURE_2D, hdrA_);
            p.tex("uDepth", 2, TEXTURE_2D, gDepth_);
            p.mat4("uInvPV", invPVJ_.m);
            p.f2("uScreen", static_cast<float>(rw_), static_cast<float>(rh_));
            p.f3("uAmbient", ambient_[0], ambient_[1], ambient_[2]);
            bankUniforms(p);
        } else {
            p.tex("uTintField", 1, TEXTURE_2D, textures_.at(fields_.tint).id);
            p.tex("uMaterial", 2, TEXTURE_2D, textures_.at(fields_.material).id);
            p.f1("uWet", env_.wet > 0 ? env_.wet : env_.rain);
        }
    }
    int kind = -1;
    for (const auto* item : water ? waterSurfaces_ : solidSurfaces_) {
        const auto& m = item->gpu;
        if (!fr.aabb(m.minX, item->minY, m.minZ, m.maxX, item->maxY, m.maxZ)) continue;
        if (!shadow && kind != static_cast<int>(m.kind)) {
            kind = static_cast<int>(m.kind); p.i1("uKind", kind);
        }
        g_.BindVertexArray(m.vao);
        g_.DrawElements(TRIANGLES, static_cast<GLsizei>(m.verts), UNSIGNED_INT, nullptr);
        if (!shadow) ++modelsDrawn_;
    }
    g_.BindVertexArray(0);
}
} // namespace astratto
