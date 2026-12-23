# PARADISO — World Development Directive

**Project:** DarkProject  
**Engine:** Astratto  
**Authority:** GDD 5.0 / Map 3.0, particularly §8  
**Target:** PARADISO

## Objective

Turn the GDD into a complete, physically navigable 3D island. Extend Astratto to support efficient textured polygonal terrain and static meshes alongside existing voxel geometry. Build the geography first. Roads, land reservations and environmental detail follow. Permanent buildings start in Phase 4; interactive interiors follow in Phase 5.

## Non-negotiable rules

- Work directly in **PARADISO**. Every task must advance its actual geometry, visuals, accessibility or functionality. Do not construct a separate demonstration world. Use isolated regression fixtures only where necessary; this assignment does not waive the GDD's release validation gates.
- The GDD is the spatial source of truth. Import its coordinate registers as data; do not eyeball reference photographs, improvise geography, rescale the island, relocate facilities or invent missing coordinates. Report incomplete or conflicting specifications for approval before proceeding.
- Retain existing voxel compatibility. Extend the renderer, asset pipeline, collision and navigation systems to support arbitrary non-grid-aligned triangle meshes, continuous slopes, static architectural meshes and compatible materials. Audit Astratto before selecting implementation details. Do not create a second engine.
- Keep one world coordinate system: E,N,H in meters; engine X=E, Y=H, Z=−N; origin near the island center; 1 m per voxel reference; character scale approximately 1.8 m. Verify import axes, scale, transforms and height datum. Mesh vertices need not snap to the voxel grid.
- Use economical polygon counts, intentional textures, clear silhouettes, coherent materials and lighting. Follow approved visual specifications and references. Do not copy external game assets or pursue photorealism. Profile on the agreed target hardware; record frame time, memory and streaming costs before setting numeric budgets.
- Preserve stable county, city, district, route, property, facility, unit and activity IDs; names are display data. Current cities: Paradise City, Ventura, Octavia, Suerte. No new titles, facilities or resident slots without design approval.
- Advance in order: a phase passes only when its deliverables, in-engine captures and validation results are reviewed and approved. A rendered screenshot alone is not proof of correct geometry, collision, navigation or functionality.

## Phase 1 — Island geography and terrain

**Build:** The full island as a continuous polygonal terrain surface. Minimum engine support for loading, rendering, grounding and traversing that surface ships with this phase. Create the actual coastline, ocean boundary, Mount Paradiso, Great Lake, river channels, valleys, hills, beaches, cliffs, plateaus and regional terrain transitions. Use terrain meshes or an appropriate heightfield-derived mesh with separate irregular rock meshes where required. Establish terrain materials and water surfaces. No buildings or decorative city blockouts.

**GDD targets:** 10.000 km² vector coastline area including inland water; Mount Paradiso peak 480 m; Great Lake surface 65 m and area approximately 0.600 km²; four county and sixteen district boundary polygons. Use the exact coastline and waterway vertices in §8.2. Reserve urban envelopes; do not flatten the island to accommodate them.

**Gate:** Complete island visible and traversable in PARADISO; map-aligned coastline and county overlays; verified elevations, area, water boundaries and character scale; no terrain holes, unintended seams, collision mismatch or unexplained deviations. Capture overhead, cardinal aerial, summit, shoreline, river/lake and ground-level views. Deliver editable terrain, height/mesh data, collision, water and geographic validation report.

## Phase 2 — Infrastructure and circulation

**Build:** Paradise Highway, all city streets, alleys, trails, sidewalks, bridges, crossings, ramps, drainage reservations and route connections. Author actual road geometry from §8.3 centerlines and widths; grade roads into terrain without moving the approved alignments. Preserve Octavia's two diagonal avenues, Concordia Square and Government House sightline. Extend mesh/voxel collision, surface queries and pedestrian navigation in PARADISO.

**Gate:** All 106 public route records resolve to one connected network; 18 existing crossing reservations are accounted for; routes, sidewalks, grades and crossings are physically traversable where designated. Validate route widths, centerline deviations, terrain seams, bridge clearance, collision and route execution using player movement and test NPC navigation. Capture each city's approaches, major intersections, bridges and route/collision overlays. No permanent buildings.

## Phase 3 — Parcel layout and exterior world

**Build:** Translate §8.4–8.12 into labeled parcel and exterior reservations. Place flat footprint markers, no permanent building meshes. Establish district land use, building pads and access approaches; preserve public squares, gardens, urban green spaces, outlying areas, recreation and campus boundaries. Author landscape dressing, retaining walls, vegetation, environmental materials and noninteractive roadside infrastructure. Validate visibility, culling, terrain partitioning and mesh/voxel scene compatibility using existing supported assets only as temporary test fixtures.

**Gate:** Verify all 70 ownable properties (OP), 105 facilities (FAC), 175 distinct addressed-site reservations, 32 compound reservations, 18 campus shells and 9+9 recreation-hole reservations against their GDD coordinates, footprints, capacities and access requirements. No overlapping reservations where prohibited, blocked approaches or unapproved development. Compound reservations bind only to validated eligible sites; do not create 32 extra buildings. Capture overhead parcel/ID overlays, each district at street level, public spaces and landmark sightlines. Deliver a machine-readable site/route inventory and measured placement/clearance report.

## Phase 4 — Permanent architecture

**Build:** Convert validated footprints into permanent structural building shells and interiors by facility/property ID. Use authored polygonal meshes or supported voxel construction; use mesh architecture wherever it increases visual fidelity or geometric flexibility. Model walls, floors, roofs, partitions, stairs, windows, door openings and accessible circulation. Respect exterior dimensions, floor count, room zoning, unit capacity, lower-level portal reservations and entry approaches. Preserve district character: tropical coastal, traditional American urban, Mediterranean-American Grand Manner and desert resort. Use the actual building plans, not generic replacement shells.

**Separate:** Static structure from interactive objects. Export named anchors for doors, furnishings, counters, service desks, equipment, NPC use points and authorized entrance links. Do not bake moving doors, usable furniture or other SmartObjects into a static mesh. Provide collision proxies, room/zone bounds, materials and navigation interfaces. Validate interior streaming, stair movement, world/interior continuity and save/load positioning.

**Gate:** Every required shell, unit, floor and entry is accounted for; all geometry matches validated parcel reservations; entrances and accessible interiors are passable, collision agrees with visuals, and landmark sightlines remain clear. Capture each shell exterior and interior, doorway/stair tests, anchor markers and navigation overlays. Deliver editable models, imported assets, stable-ID mappings and an anchor manifest ready for engineering.

## Phase 5 — SmartObject commissioning and world acceptance

**Build:** Engineers populate approved structural shells with the GDD's functional SmartObjects: doors, furniture, fixtures, services, storage, equipment, interaction markers and NPC task anchors. The modeling developer supplies remaining asset and environmental refinements. Bind each SmartObject to its stable instance/site/room ID, transform, owning service, permissions, collision, interaction state, persistence and navigation. Test voxel and mesh structures through the same gameplay interfaces. No fake services, duplicate NPCs, automatically funded businesses or visual-only substitutes for required functionality.

**Gate:** Validate all 175 addressed-site approaches, 18 campus entries, property/facility room and unit functions, actual interaction reachability, save/reload, resident navigation and the 500-resident cap. Profile representative urban/rural areas, interior transitions and island traversal; resolve blocking regressions. Generate the complete Map 3.0 engineering companion: source geometry, terrain, route/site/room manifests, entries, land-use samples, anchors, facade/signage records and QA results. Run applicable GDD DevMap and PARADISO acceptance checks before release. Capture final comparison views and record unresolved issues; do not label incomplete work complete.

## Mandatory capture and iteration loop

For every meaningful change and at the end of each work session:

1. Launch the current PARADISO build; inspect the affected area in-engine.
2. Capture persistent reference screenshots from fixed repeatable cameras plus any new problem viewpoints. Include overhead, aerial, player-height, interior and debugging views as applicable to the phase.
3. Compare against the GDD coordinate overlays and approved visual references; record discrepancies, not just attractive images.
4. Correct deviations and capture the **same viewpoints again**. Retain before/after evidence.
5. Submit build/commit ID, phase, camera position/orientation, site/route ID where applicable, pass/fail checks and outstanding blockers.

Store captures under `PARADISO/QA/Phase_01` through `Phase_05` (or the repository's equivalent). External modeling renders supplement but never replace in-engine captures. Keep editable source assets and reproducible imports in the project's established version-control workflow.

## Definition of done

The deliverable is **PARADISO**, not isolated models, experimental engine features or screenshots. Geographic correctness precedes architecture; architecture precedes functional commissioning. All five phase gates must pass with reproducible builds, measured GDD compliance and reviewed in-engine evidence. If a requirement cannot be implemented or a specification is missing, stop the affected work, document the blocker and obtain a decision. Do not silently substitute a different design.
