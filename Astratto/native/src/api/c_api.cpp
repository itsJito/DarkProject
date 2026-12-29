// Astratto Engine - the C interface: the one door in the wall. Nothing C++ crosses it, in either direction.
#include <cstddef>
#include <cstring>
#include <exception>
#include <new>
#include <vector>

#include "astratto/astratto.h"
#include "astratto/astratto_module.h"
#include "audio/audio_service.h"
#include "core/engine.h"
#include "modules/module_host.h"
#include "render/chunk_mesher.h"
#include "render/renderer.h"
#include "console/console.h"
#include "script/servello.h"
#include <string>
#include <unordered_map>

using astratto::Engine;

#if defined(_MSC_VER) && defined(_DEBUG)
#  include <crtdbg.h>
#  include <cstdlib>
namespace {
// a checked build (build.bat checked) has its own debug runtime: what it finds is written out and ends the process,
// rather than waiting on a dialog nobody will answer on a build machine
const bool checkedReports = [] {
    for (int kind : {_CRT_WARN, _CRT_ERROR, _CRT_ASSERT}) { _CrtSetReportMode(kind, _CRTDBG_MODE_FILE); _CrtSetReportFile(kind, _CRTDBG_FILE_STDERR); }
    _set_abort_behavior(0, _WRITE_ABORT_MSG | _CALL_REPORTFAULT);
    return true;
}();
}  // namespace
#endif

// The layouts the other side of the bridge writes by hand: if one of these moves, so must every binding (and
// astratto_layout below tells a binding the sizes, so that it can check itself when it loads).
static_assert(sizeof(astratto_record) == 8, "record header");
static_assert(sizeof(astratto_block_def) == 12, "block def");
static_assert(sizeof(astratto_cmd_block_set) == 24, "block set");
static_assert(sizeof(astratto_cmd_handle) == 16, "handle command");
static_assert(sizeof(astratto_cmd_door_seal) == 24, "door seal");
static_assert(sizeof(astratto_cmd_nav_tuning) == 24, "nav tuning");
static_assert(sizeof(astratto_cmd_path_request) == 48, "path request");
static_assert(sizeof(astratto_cmd_sight_request) == 40, "sight request");
static_assert(sizeof(astratto_cmd_ray_query) == 40, "ray query");
static_assert(sizeof(astratto_evt_path_result) == 24, "path result");
static_assert(sizeof(astratto_evt_sight_result) == 16, "sight result");
static_assert(sizeof(astratto_evt_ray_result) == 48, "ray result");
static_assert(sizeof(astratto_evt_error) == 24 && offsetof(astratto_evt_error, handle) == 16, "error event");
static_assert(sizeof(astratto_frame_io) == 40 && offsetof(astratto_frame_io, commands) == 8 && offsetof(astratto_frame_io, events) == 24, "frame");
static_assert(sizeof(astratto_block_table) == 16, "block table");
static_assert(sizeof(astratto_snapshot_io) == 24, "snapshot");
static_assert(sizeof(astratto_config) == 24, "config");
static_assert(sizeof(astratto_cmd_mover_create) == 48 && offsetof(astratto_cmd_mover_create, x) == 16, "mover create");
static_assert(sizeof(astratto_evt_agent) == 32, "agent event");
static_assert(sizeof(astratto_action) == 28 && sizeof(astratto_consideration) == 24, "policy parts");
static_assert(sizeof(astratto_cmd_voice_play) == 72, "voice play");
static_assert(sizeof(astratto_render_block) == 12, "render block");
static_assert(sizeof(astratto_shape_def) == 12, "shape def");
static_assert(sizeof(astratto_render_table) == 48 && offsetof(astratto_render_table, blocks) == 8 && offsetof(astratto_render_table, shapes) == 24 && offsetof(astratto_render_table, boxes) == 32, "render table");
static_assert(sizeof(astratto_rcmd_foliage) == 168 && sizeof(astratto_rcmd_props) == 16 && sizeof(astratto_rcmd_decals) == 32, "2.1 render layer records");
static_assert(sizeof(astratto_cmd_rigid_create) == 128 && sizeof(astratto_cmd_joint_create) == 88 && sizeof(astratto_evt_rigid_impact) == 80 && sizeof(astratto_snap_rigid) == 88, "2.2 Impulsis records");
static_assert(sizeof(astratto_mesh_io) == 72 && offsetof(astratto_mesh_io, blocks) == 32 && offsetof(astratto_mesh_io, opaque) == 48 && offsetof(astratto_mesh_io, opaque_bytes) == 64, "mesh io");

struct astratto_engine {
    Engine impl;
    std::unordered_map<std::string, std::string> shaders;     // handed over by name before a renderer is made
    explicit astratto_engine(const astratto_config& c) : impl(c) {}
};
struct astratto_renderer { astratto::Renderer impl; };
struct astratto_mesher {
    astratto::ChunkMesher impl;
    std::vector<uint8_t> cells, light;     // a column of an engine world, copied out for meshing
    explicit astratto_mesher(const astratto_render_table& t) : impl(t) {}
};

namespace {

thread_local int32_t createStatus = ASTRATTO_OK;

/** Runs a call's body; whatever it throws stays on this side of the boundary. */
template <typename F> int32_t guarded(astratto_engine* e, F&& body) {
    if (e == nullptr) return ASTRATTO_ERR_ARGUMENT;
    try { return body(e->impl); }
    catch (const std::bad_alloc&) { e->impl.fail("out of memory"); return ASTRATTO_ERR_MEMORY; }
    catch (const std::exception& x) { e->impl.fail(x.what()); return ASTRATTO_ERR_INTERNAL; }
    catch (...) { e->impl.fail("unknown failure"); return ASTRATTO_ERR_INTERNAL; }
}

/** The same, for a renderer. */
template <typename F> int32_t rguarded(astratto_renderer* r, F&& body) {
    if (r == nullptr) return ASTRATTO_ERR_ARGUMENT;
    try { return body(r->impl); }
    catch (const std::bad_alloc&) { r->impl.fail("out of memory"); return ASTRATTO_ERR_MEMORY; }
    catch (const std::exception& x) { r->impl.fail(x.what()); return ASTRATTO_ERR_INTERNAL; }
    catch (...) { r->impl.fail("unknown failure"); return ASTRATTO_ERR_INTERNAL; }
}

struct Layout { const char* name; uint32_t size; };
#define L(T) {#T, static_cast<uint32_t>(sizeof(T))}
const Layout LAYOUTS[] = {
    L(astratto_config), L(astratto_block_def), L(astratto_block_table), L(astratto_world_desc), L(astratto_world_view), L(astratto_record),
    L(astratto_cmd_block_set), L(astratto_edit_fill), L(astratto_edit_box), L(astratto_edit_light_fill), L(astratto_edit_light_set), L(astratto_edit_column),
    L(astratto_cmd_handle), L(astratto_cmd_door_seal), L(astratto_cmd_nav_tuning), L(astratto_cmd_path_request), L(astratto_cmd_sight_request),
    L(astratto_cmd_walk_query), L(astratto_cmd_ray_query), L(astratto_evt_error), L(astratto_evt_path_result), L(astratto_evt_sight_result),
    L(astratto_evt_walk_result), L(astratto_evt_ray_result),
    L(astratto_cmd_surface), L(astratto_cmd_gravity), L(astratto_cmd_mover_create), L(astratto_cmd_mover_input), L(astratto_cmd_body_place),
    L(astratto_cmd_body_impulse), L(astratto_cmd_ragdoll_create), L(astratto_cmd_ragdoll_pose), L(astratto_cmd_ragdoll_hit), L(astratto_cmd_ragdoll_impulse),
    L(astratto_cmd_ragdoll_control), L(astratto_cmd_disturb), L(astratto_cmd_ragdoll_carry), L(astratto_sydney_profile), L(astratto_cmd_sydney_profile),
    L(astratto_cmd_ragdoll_intent), L(astratto_cmd_ragdoll_traits), L(astratto_evt_ragdoll_impact),
    L(astratto_softbody_particle), L(astratto_softbody_stick), L(astratto_softbody_limit), L(astratto_cmd_softbody_create), L(astratto_cmd_softbody_impulse),
    L(astratto_vehicle_desc), L(astratto_cmd_vehicle_create), L(astratto_cmd_vehicle_input), L(astratto_evt_body), L(astratto_evt_ragdoll_state),
    L(astratto_evt_vehicle_impact),
    L(astratto_consideration), L(astratto_action), L(astratto_cmd_policy_create), L(astratto_cmd_agent_create), L(astratto_cmd_agent_fact),
    L(astratto_cmd_agent_target), L(astratto_cmd_agent_goal), L(astratto_cmd_agent_policy), L(astratto_cmd_agent_force), L(astratto_cmd_noise), L(astratto_evt_agent),
    L(astratto_sound_desc), L(astratto_cmd_listener), L(astratto_cmd_voice_play), L(astratto_cmd_voice_set), L(astratto_cmd_voice_stop), L(astratto_cmd_audio_mix), L(astratto_cmd_audio_pause), L(astratto_stream_io),
    L(astratto_frame_io), L(astratto_stats), L(astratto_snap_mover), L(astratto_snap_ragdoll), L(astratto_snap_softbody), L(astratto_snap_vehicle),
    L(astratto_snap_agent), L(astratto_audio_stats), L(astratto_snapshot_io), L(astratto_evt_module_log), L(astratto_module_host), L(astratto_module),
    L(astratto_render_block), L(astratto_shape_def), L(astratto_render_table), L(astratto_mesh_io),
    L(astratto_renderer_desc), L(astratto_texture_desc), L(astratto_texture_update), L(astratto_world_look), L(astratto_rcmd_camera), L(astratto_rcmd_env), L(astratto_rcmd_light),
    L(astratto_rcmd_model), L(astratto_rcmd_particles), L(astratto_rcmd_quads), L(astratto_rcmd_grading), L(astratto_rcmd_body), L(astratto_rcmd_world),
    L(astratto_rcmd_clear), L(astratto_rcmd_quality), L(astratto_rcmd_lens), L(astratto_rcmd_smoke), L(astratto_render_io), L(astratto_rcmd_foliage), L(astratto_rcmd_props), L(astratto_rcmd_decals),
    L(astratto_cmd_rigid_create), L(astratto_cmd_rigid_place), L(astratto_cmd_rigid_impulse), L(astratto_cmd_rigid_set), L(astratto_cmd_rigid_explode),
    L(astratto_cmd_joint_create), L(astratto_cmd_joint_motor), L(astratto_cmd_joint_limits), L(astratto_evt_rigid_impact), L(astratto_snap_rigid), L(astratto_snap_joint),
    L(astratto_script_value), L(astratto_script_io), L(astratto_script_data),
    L(astratto_console_io), L(astratto_console_paint), L(astratto_console_view)};
#undef L

}  // namespace

extern "C" {

uint32_t astratto_api_version(void) { return ASTRATTO_API_VERSION; }

#define ASTRATTO_BUILD_TEXT_IMPL(value) #value
#define ASTRATTO_BUILD_TEXT(value) ASTRATTO_BUILD_TEXT_IMPL(value)
const char* astratto_build_info(void) {
    return "Astratto Engine native core, API " ASTRATTO_BUILD_TEXT(ASTRATTO_API_MAJOR) "."
           ASTRATTO_BUILD_TEXT(ASTRATTO_API_MINOR) ", built " __DATE__ " " __TIME__
#if defined(_MSC_VER)
           " (MSVC)"
#elif defined(__clang__)
           " (Clang)"
#elif defined(__GNUC__)
           " (GCC)"
#endif
        ;
}

#undef ASTRATTO_BUILD_TEXT
#undef ASTRATTO_BUILD_TEXT_IMPL

uint32_t astratto_layout(const char* name) {
    if (name == nullptr) return 0;
    for (const Layout& l : LAYOUTS) if (std::strcmp(l.name, name) == 0) return l.size;
    return 0;
}

int32_t astratto_create_status(void) { return createStatus; }

astratto_engine* astratto_create(const astratto_config* config) {
    createStatus = ASTRATTO_OK;
    if (config == nullptr || config->struct_size < 16) { createStatus = ASTRATTO_ERR_ARGUMENT; return nullptr; }
    // a caller built for another major version would misread what it is given; one built for a later minor of this
    // major asks for things this engine has not got
    if ((config->api_version >> 16) != ASTRATTO_API_MAJOR || (config->api_version & 0xFFFFu) > ASTRATTO_API_MINOR) { createStatus = ASTRATTO_ERR_VERSION; return nullptr; }
    astratto_config c{};
    std::memcpy(&c, config, config->struct_size < sizeof(c) ? config->struct_size : sizeof(c));
    c.struct_size = sizeof(c);
    try { return new astratto_engine(c); }
    catch (const std::bad_alloc&) { createStatus = ASTRATTO_ERR_MEMORY; }
    catch (...) { createStatus = ASTRATTO_ERR_INTERNAL; }
    return nullptr;
}

void astratto_destroy(astratto_engine* engine) { delete engine; }

const char* astratto_last_error(astratto_engine* engine) { return engine == nullptr ? "no engine" : engine->impl.error(); }

int32_t astratto_handles_reserve(astratto_engine* engine, uint32_t kind, uint32_t count, astratto_handle* out) {
    return guarded(engine, [&](Engine& e) { return e.reserve(kind, count, out); });
}

int32_t astratto_release(astratto_engine* engine, astratto_handle handle) {
    return guarded(engine, [&](Engine& e) { return e.release(handle); });
}

int32_t astratto_world_block_table(astratto_engine* engine, const astratto_block_table* table) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (table == nullptr || table->struct_size < sizeof(astratto_block_table) || table->count > 256 || (table->count > 0 && table->defs == nullptr)) { e.fail("bad block table"); return ASTRATTO_ERR_ARGUMENT; }
        e.table().set(table->defs, table->count);
        return ASTRATTO_OK;
    });
}

int32_t astratto_world_create(astratto_engine* engine, const astratto_world_desc* desc, astratto_handle* out) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (desc == nullptr || out == nullptr || desc->struct_size < sizeof(astratto_world_desc)) { e.fail("bad world description"); return ASTRATTO_ERR_ARGUMENT; }
        return e.createWorld(*desc, out);
    });
}

int32_t astratto_world_get_view(astratto_engine* engine, astratto_handle world, astratto_world_view* out) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (out == nullptr || out->struct_size < sizeof(astratto_world_view)) { e.fail("bad world view"); return ASTRATTO_ERR_ARGUMENT; }
        const astratto::VoxelWorld* w = e.worlds().get(world);
        if (w == nullptr) { e.fail("view of a world handle that is not a live world"); return ASTRATTO_ERR_HANDLE; }
        out->size_x = static_cast<uint32_t>(w->sizeX()); out->size_y = static_cast<uint32_t>(w->sizeY()); out->size_z = static_cast<uint32_t>(w->sizeZ());
        out->blocks = w->blocks(); out->light = w->light(); out->pristine = w->pristine();
        out->cells = static_cast<uint64_t>(w->sizeX()) * static_cast<uint64_t>(w->sizeY()) * static_cast<uint64_t>(w->sizeZ());
        out->edits = w->edits(); out->nav_version = w->navVersion(); out->light_version = w->lightVersion();
        return ASTRATTO_OK;
    });
}

int32_t astratto_world_edit(astratto_engine* engine, astratto_handle world, const uint8_t* records, uint32_t bytes) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (bytes > 0 && records == nullptr) { e.fail("no edit records"); return ASTRATTO_ERR_ARGUMENT; }
        return e.edit(world, records, bytes);
    });
}

int32_t astratto_world_set(astratto_engine* engine, astratto_handle world, int32_t x, int32_t y, int32_t z, uint32_t block) {
    // the hottest call, but a set that relights can allocate: guarded like the rest (a try costs nothing until it throws)
    return guarded(engine, [&](Engine& e) { return e.setCell(world, x, y, z, block); });
}

int32_t astratto_frame(astratto_engine* engine, astratto_frame_io* io) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (io == nullptr || io->struct_size < sizeof(astratto_frame_io) || (io->command_bytes > 0 && io->commands == nullptr)) { e.fail("bad frame"); return ASTRATTO_ERR_ARGUMENT; }
        const int32_t status = e.frame(io->commands, io->command_bytes, io->dt);
        io->events = e.events().empty() ? nullptr : e.events().data();
        io->event_bytes = static_cast<uint32_t>(e.events().size());
        io->event_count = e.eventCount();
        return status;
    });
}

int32_t astratto_snapshot(astratto_engine* engine, astratto_snapshot_io* io) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (io == nullptr || io->struct_size < sizeof(astratto_snapshot_io)) { e.fail("bad snapshot request"); return ASTRATTO_ERR_ARGUMENT; }
        return e.snapshot(io->kind, &io->data, &io->bytes);
    });
}

int32_t astratto_sound_create(astratto_engine* engine, const astratto_sound_desc* desc, astratto_handle* out) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (desc == nullptr || out == nullptr || desc->struct_size < sizeof(astratto_sound_desc)) { e.fail("bad sound description"); return ASTRATTO_ERR_ARGUMENT; }
        astratto::AudioService* a = e.service<astratto::AudioService>();
        return a ? a->createSound(e, *desc, out) : ASTRATTO_ERR_UNSUPPORTED;
    });
}

int32_t astratto_stream_create(astratto_engine* engine, const astratto_sound_desc* desc, astratto_handle* out) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (desc == nullptr || out == nullptr || desc->struct_size < sizeof(astratto_sound_desc)) { e.fail("bad stream description"); return ASTRATTO_ERR_ARGUMENT; }
        astratto::AudioService* a = e.service<astratto::AudioService>();
        if (a == nullptr) return ASTRATTO_ERR_UNSUPPORTED;
        if (desc->rate != 0 && static_cast<int>(desc->rate) != a->rate()) { e.fail("a stream is written at the mixer's rate"); return ASTRATTO_ERR_ARGUMENT; }
        return a->createStream(e, desc->channels, desc->frames, out);
    });
}

int32_t astratto_stream_write(astratto_engine* engine, astratto_stream_io* io) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (io == nullptr || io->struct_size < sizeof(astratto_stream_io)) { e.fail("bad stream write"); return ASTRATTO_ERR_ARGUMENT; }
        astratto::AudioService* a = e.service<astratto::AudioService>();
        io->accepted = 0;
        return a ? a->writeStream(e, io->stream, io->samples, io->frames, io->flags, &io->accepted) : ASTRATTO_ERR_UNSUPPORTED;
    });
}

int32_t astratto_audio_render(astratto_engine* engine, float* out, uint32_t frames) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (out == nullptr) { e.fail("no buffer to render into"); return ASTRATTO_ERR_ARGUMENT; }
        astratto::AudioService* a = e.service<astratto::AudioService>();
        if (a == nullptr) return ASTRATTO_ERR_UNSUPPORTED;
        if (!a->render(out, frames)) { e.fail("the engine has an audio device: it mixes for itself"); return ASTRATTO_ERR_STATE; }
        return ASTRATTO_OK;
    });
}

int32_t astratto_module_load(astratto_engine* engine, const char* path, const char* config, astratto_handle* out) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        astratto::ModuleHost* m = e.service<astratto::ModuleHost>();
        return m ? m->load(e, path, config, out) : ASTRATTO_ERR_UNSUPPORTED;
    });
}

// ------------------------------------------------------------------ rendering: the mesher (1.1)
astratto_mesher* astratto_mesher_create(const astratto_render_table* table) {
    if (table == nullptr || table->struct_size < sizeof(astratto_render_table) || table->block_count > 256 || (table->block_count > 0 && table->blocks == nullptr)
        || (table->shape_count > 0 && table->shapes == nullptr) || (table->box_count > 0 && table->boxes == nullptr)) return nullptr;
    for (uint32_t i = 0; i < table->shape_count; i++) if (static_cast<uint64_t>(table->shapes[i].first_box) + table->shapes[i].box_count > table->box_count) return nullptr;
    try { return new astratto_mesher(*table); }
    catch (...) { return nullptr; }
}

void astratto_mesher_destroy(astratto_mesher* mesher) { delete mesher; }

namespace {
int32_t meshInto(astratto_mesher* mesher, astratto_mesh_io* io) {
    if (!mesher->impl.mesh(*io)) return ASTRATTO_ERR_ARGUMENT;
    const auto& o = mesher->impl.opaque();
    const auto& t = mesher->impl.translucent();
    io->opaque = o.empty() ? nullptr : o.data();
    io->opaque_bytes = static_cast<uint32_t>(o.size());
    io->translucent = t.empty() ? nullptr : t.data();
    io->translucent_bytes = static_cast<uint32_t>(t.size());
    return ASTRATTO_OK;
}
}  // namespace

int32_t astratto_mesh_column(astratto_mesher* mesher, astratto_mesh_io* io) {
    if (mesher == nullptr || io == nullptr || io->struct_size < sizeof(astratto_mesh_io)) return ASTRATTO_ERR_ARGUMENT;
    try { return meshInto(mesher, io); }
    catch (const std::bad_alloc&) { return ASTRATTO_ERR_MEMORY; }
    catch (...) { return ASTRATTO_ERR_INTERNAL; }
}

int32_t astratto_mesh_world_column(astratto_mesher* mesher, astratto_engine* engine, astratto_handle world, int32_t column_x, int32_t column_z, uint32_t flags, astratto_mesh_io* out) {
    if (mesher == nullptr || engine == nullptr || out == nullptr || out->struct_size < sizeof(astratto_mesh_io)) return ASTRATTO_ERR_ARGUMENT;
    try {
        const astratto::VoxelWorld* w = engine->impl.worlds().get(world);
        if (w == nullptr) return ASTRATTO_ERR_HANDLE;
        if (column_x < 0 || column_z < 0 || column_x >= w->columnsX() || column_z >= w->columnsZ()) return ASTRATTO_ERR_ARGUMENT;
        astratto::copyColumn(*w, column_x, column_z, mesher->cells, mesher->light);
        astratto_mesh_io io{};
        io.struct_size = sizeof(io); io.flags = flags; io.size_y = static_cast<uint32_t>(w->sizeY());
        io.origin_x = column_x * 16; io.origin_z = column_z * 16; io.world_x = w->sizeX(); io.world_z = w->sizeZ();
        io.blocks = mesher->cells.data(); io.light = mesher->light.data();
        const int32_t st = meshInto(mesher, &io);
        *out = io;
        return st;
    } catch (const std::bad_alloc&) { return ASTRATTO_ERR_MEMORY; }
    catch (...) { return ASTRATTO_ERR_INTERNAL; }
}

// ------------------------------------------------------------------ rendering: the renderer (2.0)

int32_t astratto_renderer_shader(astratto_engine* engine, const char* name, const char* source) {
    if (engine == nullptr || name == nullptr || source == nullptr) return ASTRATTO_ERR_ARGUMENT;
    try { engine->shaders[name] = source; return ASTRATTO_OK; }
    catch (...) { return ASTRATTO_ERR_MEMORY; }
}

int32_t astratto_renderer_create(astratto_engine* engine, const astratto_renderer_desc* desc, astratto_renderer** out) {
    return guarded(engine, [&](Engine& e) -> int32_t {
        if (desc == nullptr || out == nullptr || desc->struct_size < sizeof(astratto_renderer_desc)) { e.fail("bad renderer description"); return ASTRATTO_ERR_ARGUMENT; }
        *out = nullptr;
        std::unique_ptr<astratto_renderer> r(new astratto_renderer());
        if (!r->impl.create(*desc, engine->shaders)) {
            e.fail(std::string("renderer: ") + r->impl.error());
            return std::string(r->impl.error()).find("OpenGL 4.5") != std::string::npos ? ASTRATTO_ERR_UNSUPPORTED : ASTRATTO_ERR_INTERNAL;
        }
        *out = r.release();
        return ASTRATTO_OK;
    });
}

void astratto_renderer_destroy(astratto_renderer* renderer) { delete renderer; }

const char* astratto_renderer_error(astratto_renderer* renderer) { return renderer == nullptr ? "no renderer" : renderer->impl.error(); }

int32_t astratto_render_texture(astratto_renderer* renderer, const astratto_texture_desc* desc, uint32_t* out) {
    return rguarded(renderer, [&](astratto::Renderer& r) -> int32_t {
        if (desc == nullptr || out == nullptr || desc->struct_size < sizeof(astratto_texture_desc)) { r.fail("bad texture description"); return ASTRATTO_ERR_ARGUMENT; }
        return r.texture(*desc, out);
    });
}

int32_t astratto_render_texture_update(astratto_renderer* renderer, const astratto_texture_update* update) {
    return rguarded(renderer, [&](astratto::Renderer& r) -> int32_t {
        if (update == nullptr || update->pixels == nullptr || update->struct_size < sizeof(astratto_texture_update)) { r.fail("bad texture update"); return ASTRATTO_ERR_ARGUMENT; }
        return r.textureUpdate(update->id, update->pixels, update->bytes);
    });
}

int32_t astratto_render_mesh(astratto_renderer* renderer, const float* vertices, uint32_t vertex_count, uint32_t* out) {
    return rguarded(renderer, [&](astratto::Renderer& r) -> int32_t {
        if (out == nullptr) { r.fail("nowhere to put the mesh"); return ASTRATTO_ERR_ARGUMENT; }
        return r.mesh(vertices, vertex_count, out);
    });
}

int32_t astratto_render_surface(astratto_renderer* renderer, const astratto_surface_desc* desc, uint32_t* out) {
    return rguarded(renderer, [&](astratto::Renderer& r) -> int32_t {
        if (desc == nullptr || desc->struct_size < sizeof(astratto_surface_desc) || out == nullptr) {
            r.fail("bad indexed surface description"); return ASTRATTO_ERR_ARGUMENT;
        }
        return r.surface(*desc, out);
    });
}

int32_t astratto_render_layer_mesh(astratto_renderer* renderer, uint32_t kind, const float* vertices, uint32_t vertex_count, uint32_t* out) {
    return rguarded(renderer, [&](astratto::Renderer& r) -> int32_t {
        if (out == nullptr) { r.fail("nowhere to put the mesh"); return ASTRATTO_ERR_ARGUMENT; }
        return r.layerMesh(kind, vertices, vertex_count, out);
    });
}

int32_t astratto_render_instances(astratto_renderer* renderer, uint32_t mesh, const float* data, uint32_t count, uint32_t flags) {
    return rguarded(renderer, [&](astratto::Renderer& r) { return r.instances(mesh, data, count, flags); });
}

int32_t astratto_render_release(astratto_renderer* renderer, uint32_t kind, uint32_t id) {
    return rguarded(renderer, [&](astratto::Renderer& r) { return r.release(kind, id); });
}

int32_t astratto_render_world_look(astratto_renderer* renderer, const astratto_world_look* look) {
    return rguarded(renderer, [&](astratto::Renderer& r) -> int32_t {
        if (look == nullptr || look->struct_size < ASTRATTO_WORLD_LOOK_V27_SIZE) { r.fail("bad world look"); return ASTRATTO_ERR_ARGUMENT; }
        // a 2.7 caller's look ends before ground_rank: read what it gave, the rest left empty
        astratto_world_look full{};
        std::memcpy(&full, look, look->struct_size < sizeof full ? look->struct_size : sizeof full);
        if (look->struct_size < sizeof full) full.ground_rank = nullptr;
        return r.worldLook(full);
    });
}

int32_t astratto_render_frame(astratto_renderer* renderer, astratto_engine* engine, astratto_render_io* io) {
    return rguarded(renderer, [&](astratto::Renderer& r) -> int32_t {
        if (io == nullptr || io->struct_size < offsetof(astratto_render_io, gpu_ms)) { r.fail("bad render frame"); return ASTRATTO_ERR_ARGUMENT; }
        return r.frame(engine == nullptr ? nullptr : &engine->impl, *io);
    });
}

int32_t astratto_render_read_pixels(astratto_renderer* renderer, uint32_t x, uint32_t y, uint32_t width, uint32_t height, uint8_t* out) {
    return rguarded(renderer, [&](astratto::Renderer& r) { return r.readPixels(x, y, width, height, out); });
}

// ---------------------------------------------------------------- SERVELLO
}  // extern "C"
struct astratto_script { astratto::Servello vm; std::string text; std::vector<uint8_t> saved; uint32_t asked = 0; bool outs[16] = {}; };   // asked: what the last CALL came with, and which of those it wants filled in
namespace {
template <class F> int32_t scripted(astratto_script* s, F f) {
    if (s == nullptr) return ASTRATTO_ERR_ARGUMENT;
    try { return f(s->vm); } catch (const std::bad_alloc&) { return ASTRATTO_ERR_MEMORY; } catch (...) { return ASTRATTO_ERR_INTERNAL; }
}
}  // namespace
extern "C" {

astratto_script* astratto_script_create(const astratto_script_data* ask, uint32_t* status) {
    int32_t st = ASTRATTO_ERR_ARGUMENT; astratto_script* s = nullptr;
    if (ask != nullptr && ask->data != nullptr) try {
        s = new astratto_script(); st = s->vm.load(ask->data, static_cast<size_t>(ask->bytes)) ? ASTRATTO_OK : ASTRATTO_ERR_STREAM;
        if (st != ASTRATTO_OK) { delete s; s = nullptr; }
    } catch (...) { delete s; s = nullptr; st = ASTRATTO_ERR_MEMORY; }
    if (status != nullptr) *status = static_cast<uint32_t>(st);
    return s;
}
void astratto_script_destroy(astratto_script* script) { delete script; }
int32_t astratto_script_start(astratto_script* script, const char* label) {
    return scripted(script, [&](astratto::Servello& v) -> int32_t { if (label == nullptr) return ASTRATTO_ERR_ARGUMENT; uint32_t id = v.start(label); return id == 0 ? ASTRATTO_ERR_STATE : static_cast<int32_t>(id); });
}
int32_t astratto_script_stop(astratto_script* script, uint32_t which) { return scripted(script, [&](astratto::Servello& v) -> int32_t { return v.stop(which) ? ASTRATTO_OK : ASTRATTO_ERR_HANDLE; }); }
int32_t astratto_script_interrupt(astratto_script* script) { return scripted(script, [&](astratto::Servello& v) -> int32_t { return static_cast<int32_t>(v.interrupt()); }); }
int32_t astratto_script_run(astratto_script* script, astratto_script_io* io) {
    return scripted(script, [&](astratto::Servello& v) -> int32_t {
        if (io == nullptr || io->struct_size < sizeof(astratto_script_io)) return ASTRATTO_ERR_ARGUMENT;
        if (io->answer >= 0) { 
            astratto::Servello::Value give[16]; uint32_t n = 0;
            for (uint32_t i = 0; i < script->asked; i++) if (script->outs[i]) give[n++] = {static_cast<uint8_t>(io->args[i].kind), io->args[i].bits};
            if (io->answer > 2 || !v.reply(static_cast<astratto::Servello::Answer>(io->answer), give, n)) return ASTRATTO_ERR_STATE;
        }
        if (io->advance_ms > 0) v.advance(io->advance_ms);
        astratto::Servello::Happened h; if (!v.run(h)) return ASTRATTO_ERR_STATE;
        io->answer = ASTRATTO_SCRIPT_UNANSWERED; io->advance_ms = 0; io->event = h.what; io->script = h.script; io->op = h.op; io->argc = h.argc;
        script->text = h.text; io->text = script->text.c_str();
        for (uint32_t i = 0; i < h.argc; i++) { const std::string* t = h.args[i].kind == astratto::Servello::TEXT ? v.text(h.args[i].bits) : nullptr; io->args[i] = {h.args[i].kind, h.args[i].bits, t == nullptr ? nullptr : t->c_str()}; script->outs[i] = h.args[i].kind == astratto::Servello::OUT; }
        script->asked = h.what == astratto::Servello::CALL ? h.argc : 0;
        return ASTRATTO_OK;
    });
}
int32_t astratto_script_get(astratto_script* script, const char* name, astratto_script_value* out) {
    return scripted(script, [&](astratto::Servello& v) -> int32_t {
        astratto::Servello::Value x; if (name == nullptr || out == nullptr) return ASTRATTO_ERR_ARGUMENT;
        if (!v.get(name, x)) return ASTRATTO_ERR_HANDLE;
        const std::string* t = x.kind == astratto::Servello::TEXT ? v.text(x.bits) : nullptr; *out = {x.kind, x.bits, t == nullptr ? nullptr : t->c_str()}; return ASTRATTO_OK;
    });
}
int32_t astratto_script_set(astratto_script* script, const char* name, const astratto_script_value* value) {
    return scripted(script, [&](astratto::Servello& v) -> int32_t {
        if (name == nullptr || value == nullptr) return ASTRATTO_ERR_ARGUMENT;
        astratto::Servello::Value x; x.kind = static_cast<uint8_t>(value->kind); x.bits = value->bits; return v.set(name, x) ? ASTRATTO_OK : ASTRATTO_ERR_HANDLE;
    });
}
int32_t astratto_script_save(astratto_script* script, astratto_script_data* out) {
    return scripted(script, [&](astratto::Servello& v) -> int32_t { if (out == nullptr) return ASTRATTO_ERR_ARGUMENT; script->saved = v.save(); *out = {script->saved.data(), script->saved.size()}; return ASTRATTO_OK; });
}
int32_t astratto_script_restore(astratto_script* script, const astratto_script_data* saved) {
    return scripted(script, [&](astratto::Servello& v) -> int32_t { if (saved == nullptr) return ASTRATTO_ERR_ARGUMENT; return v.restore(saved->data, static_cast<size_t>(saved->bytes)) ? ASTRATTO_OK : ASTRATTO_ERR_STREAM; });
}

// ---------------------------------------------------------------- the console
}  // extern "C"
struct astratto_console { astratto::Console c; astratto::Console::Happened now; std::vector<const char*> args; std::string text; std::vector<astratto_console_paint> paint; };
namespace {
template <class F> int32_t consoled(astratto_console* s, F f) {
    if (s == nullptr) return ASTRATTO_ERR_ARGUMENT;
    try { return f(s->c); } catch (const std::bad_alloc&) { return ASTRATTO_ERR_MEMORY; } catch (...) { return ASTRATTO_ERR_INTERNAL; }
}
}  // namespace
extern "C" {
astratto_console* astratto_console_create(const char* name, const char* version) {
    try { return new astratto_console{astratto::Console(name == nullptr ? "" : name, version == nullptr ? "" : version), {}, {}, {}, {}}; } catch (...) { return nullptr; }
}
void astratto_console_destroy(astratto_console* console) { delete console; }
int32_t astratto_console_command(astratto_console* console, const char* name, const char* help) {
    return consoled(console, [&](astratto::Console& c) -> int32_t { if (name == nullptr || *name == 0) return ASTRATTO_ERR_ARGUMENT; c.command(name, help == nullptr ? "" : help); return ASTRATTO_OK; });
}
int32_t astratto_console_variable(astratto_console* console, const char* name, const char* def, const char* help) {
    return consoled(console, [&](astratto::Console& c) -> int32_t { if (name == nullptr || *name == 0) return ASTRATTO_ERR_ARGUMENT; c.variable(name, def == nullptr ? "" : def, help == nullptr ? "" : help); return ASTRATTO_OK; });
}
const char* astratto_console_get(astratto_console* console, const char* name) {
    if (console == nullptr || name == nullptr) return nullptr; try { auto v = console->c.get(name); return v == nullptr ? nullptr : v->c_str(); } catch (...) { return nullptr; }
}
int32_t astratto_console_set(astratto_console* console, const char* name, const char* value) {
    return consoled(console, [&](astratto::Console& c) -> int32_t { if (name == nullptr || value == nullptr) return ASTRATTO_ERR_ARGUMENT; return c.set(name, value) ? ASTRATTO_OK : ASTRATTO_ERR_HANDLE; });
}
int32_t astratto_console_folder(astratto_console* console, const char* path) { return consoled(console, [&](astratto::Console& c) -> int32_t { if (path == nullptr) return ASTRATTO_ERR_ARGUMENT; c.folder(path); return ASTRATTO_OK; }); }
int32_t astratto_console_run(astratto_console* console, const char* line, uint32_t typed) { return consoled(console, [&](astratto::Console& c) -> int32_t { if (line == nullptr) return ASTRATTO_ERR_ARGUMENT; return static_cast<int32_t>(c.run(line, typed != 0)); }); }
int32_t astratto_console_key(astratto_console* console, const char* key) { return consoled(console, [&](astratto::Console& c) -> int32_t { if (key == nullptr) return ASTRATTO_ERR_ARGUMENT; return static_cast<int32_t>(c.key(key)); }); }
int32_t astratto_console_startup(astratto_console* console) { return consoled(console, [&](astratto::Console& c) -> int32_t { return static_cast<int32_t>(c.startup()); }); }
int32_t astratto_console_input(astratto_console* console, const char* typed, uint32_t keys, int32_t page) {
    return consoled(console, [&](astratto::Console& c) -> int32_t { return static_cast<int32_t>(c.input(typed == nullptr ? "" : typed, keys, page < -1 ? -1 : page > 1 ? 1 : page)); });
}
int32_t astratto_console_next(astratto_console* console, uint32_t mark, astratto_console_io* io) {
    return consoled(console, [&](astratto::Console& c) -> int32_t {
        if (io == nullptr || io->struct_size < sizeof(astratto_console_io)) return ASTRATTO_ERR_ARGUMENT;
        c.next(mark, console->now); auto& h = console->now; console->args.clear(); for (auto& a : h.args) console->args.push_back(a.c_str());
        io->event = h.what; io->name = h.name.c_str(); io->line = h.line.c_str(); io->argc = static_cast<uint32_t>(console->args.size()); io->reserved = 0; io->args = console->args.data(); return ASTRATTO_OK;
    });
}
int32_t astratto_console_offer(astratto_console* console, const char* list) { return consoled(console, [&](astratto::Console& c) -> int32_t { if (list == nullptr) return ASTRATTO_ERR_ARGUMENT; c.offered(list); return ASTRATTO_OK; }); }
int32_t astratto_console_print(astratto_console* console, const char* text, uint32_t color) { return consoled(console, [&](astratto::Console& c) -> int32_t { if (text == nullptr) return ASTRATTO_ERR_ARGUMENT; c.print(text, color); return ASTRATTO_OK; }); }
int32_t astratto_console_toggle(astratto_console* console) { return consoled(console, [&](astratto::Console& c) -> int32_t { c.toggle(); return c.open() ? 1 : 0; }); }
const char* astratto_console_line(astratto_console* console, uint32_t back) { if (console == nullptr) return nullptr; auto l = console->c.line(back); return l == nullptr ? nullptr : l->text.c_str(); }
const char* astratto_console_text(astratto_console* console, uint32_t what) {
    if (console == nullptr || what > ASTRATTO_CONSOLE_INPUT) return nullptr; try { console->text = console->c.text(static_cast<astratto::Console::Text>(what)); return console->text.c_str(); } catch (...) { return nullptr; }
}
int32_t astratto_console_draw(astratto_console* console, astratto_console_view* view) {
    return consoled(console, [&](astratto::Console& c) -> int32_t {
        if (view == nullptr || view->struct_size < sizeof(astratto_console_view)) return ASTRATTO_ERR_ARGUMENT;
        console->paint.clear(); for (auto& p : c.view(view->width, view->height, view->dt)) console->paint.push_back({p.x, p.y, p.w, p.h, p.color, 0, p.text});
        view->count = static_cast<uint32_t>(console->paint.size()); view->reserved = 0; view->paint = console->paint.data(); return ASTRATTO_OK;
    });
}

}  // extern "C"
