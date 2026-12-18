<a id="sec-8"></a>
## 8. Paradiso Map, Spatial Content and World Authoring

<a id="sec-8-1"></a>
### 8.1. Scope, coordinate system and authority

World Design 2.3 is the authored map baseline for Paradiso. Preserve its canonical place names, property/facility identities, route alignments, district populations, campus sites and coordinate data. This section governs spatial authoring and specific property-price overrides; Sections 3–7 continue to govern simulation, legal ownership, gameplay, staffing, funding, interactions, rendering and release validation. DevMap remains the non-shipped first implementation and validation environment. The world is original fiction; no other game's map or real institution is reproduced.

**Coordinate system.** One voxel is one meter per axis; baseline character scale is approximately 1.8 m high. Geographic coordinates use local metric east (E) and north (N), with origin (0,0) near the island center. Height H is meters relative to mean sea level. Engine convention: X=E, Y=H, Z=−N; do not treat local coordinates as latitude/longitude or geographic GIS CRS. Confirm Astratto axis and scale adapters before import. Every building footprint uses southwest minimum (E,N), width in E and depth in N; plan-local axes use W/D as in its room definition. When the placed W/D is swapped, rotate the floor-plan geometry by 90° and translate to the footprint; preserve unit and operation IDs. Room-zone diagrams are gross construction reservations; walls, door apertures, stairs, accessible paths, structural clearances and actual object assets must fit within them without moving the agreed exterior envelope. Fractional road vertices are spline/control-point planning data; voxel final geometry must preserve the specified centerline within a documented tolerance.

The editable source geometry, terrain, street/facility/property/room inventories, and QA are in the companion Paradiso_Engineer_Reference_2.3.zip. The bundle is authoritative for full precision; this section rounds printed coordinates to 0.001 m where useful. Geometry and content are frozen design inputs, not a claim that all runtime tests passed. No second simulation engine, duplicate NPC, phantom service, automatically funded business or additional playable vehicles are introduced.

<a id="sec-8-2"></a>
### 8.2. National geography, counties and districts

Paradiso is a 10.000 km² playable island including inland waters. Coastline is a fixed polygon with 10,000,000 m² vector area; the 5 m land-use grid samples 9,999,875 m² and the inherited 1 m coastline mask samples 10,000,042 cells. Use the vector coastline as area authority; resolve unavoidable cell-center discretization in the final voxel import without silently changing the target. The island includes contrasting windward humid woodland and leeward dry woodland, tropical lowland orchards, beach/strand and rocky coastal buffers, central volcanic mass, central Great Lake, connected river branches, urban gardens, institutional campuses and recreation. Reserve the mountain as a visible orientation landmark and avoid flattening it to create empty development land. Mount Paradiso peak target 480 m, Great Lake surface 65 m, Lake vector area approximately 0.600 km². The terrain reference is design-conditioned at 5 m; 1 m slopes, erosion, lake discharge, bridge decks and terrain transitions must be validated in DevMap and then Paradiso. Do not imply a fully validated hydraulic model.

**Coastline** (closed ring, E,N): (-346.797, 1694.353) → (396.34, 1634.902) → (1040.392, 1407.006) → (1555.634, 1040.392) → (1833.072, 455.791) → (1813.255, -128.81) → (1971.791, -644.052) → (1555.634, -1179.111) → (961.124, -1486.274) → (346.797, -1654.719) → (-495.425, -1674.536) → (-1119.66, -1436.732) → (-1634.902, -1070.118) → (-1862.797, -485.516) → (-1833.072, 158.536) → (-1545.725, 782.771) → (-990.85, 1307.922) → (-346.797, 1694.353)

| County | Main city | Stable map ID | Area km² | Resident population | Urban envelope SW → NE (E,N) |
| --- | --- | --- | --- | --- | --- |
| Tropica | Paradise City | PC | 2.330851 | 170 | (-625, -1410) → (625, -970) |
| Palmera | Ventura | VT | 2.995630 | 140 | (1030, -280) → (1730, 220) |
| Puerto | Rockstone | RS | 1.786013 | 105 | (-850, 985) → (-225, 1385) |
| Avista | Suerte | SU | 2.887506 | 85 | (-1600, -600) → (-1200, -100) |

**Tropica County boundary.** (1555.634, -1179.111) → (961.124, -1486.274) → (346.797, -1654.719) → (-495.425, -1674.536) → (-877.525, -1528.974) → (-850, -1500) → (-700, -900) → (-100, 0) → (1572.268, -1157.724) → (1555.634, -1179.111)

**Palmera County boundary.** (1040.392, 1407.006) → (1555.634, 1040.392) → (1833.072, 455.791) → (1813.255, -128.81) → (1971.791, -644.052) → (1572.268, -1157.724) → (-100, 0) → (938.901, 1442.919) → (1040.392, 1407.006)

**Puerto County boundary.** (396.34, 1634.902) → (938.901, 1442.919) → (-100, 0) → (-520, 800) → (-1050, 900) → (-1274.578, 1039.393) → (-990.85, 1307.922) → (-346.797, 1694.353) → (396.34, 1634.902)

**Avista County boundary.** (-1119.66, -1436.732) → (-1634.902, -1070.118) → (-1862.797, -485.516) → (-1833.072, 158.536) → (-1545.725, 782.771) → (-1274.578, 1039.393) → (-1050, 900) → (-520, 800) → (-100, 0) → (-700, -900) → (-850, -1500) → (-877.525, -1528.974) → (-1119.66, -1436.732)

County boundaries partition the coastline with no overlap or gap. County display-name changes: Tropica unchanged; Palmera replaces Chabola; Puerto replaces Rocosa; Avista replaces Paramo. Ventura replaces Scab City; Rockstone replaces Rockmore. Preserve already committed internal IDs; aliases are display-name migration records, not new jurisdictions.

| District ID | Canonical district | Population | Area m² | Bounds (E,N) |
| --- | --- | --- | --- | --- |
| PC-D1 | Palmhaven | 45 | 127050 | (62.5, -1154.8) → (62.5, -970) → (-625, -970) → (-625, -1154.8) → (62.5, -1154.8) |
| PC-D2 | Civic Key | 40 | 103950 | (625, -1154.8) → (625, -970) → (62.5, -970) → (62.5, -1154.8) → (625, -1154.8) |
| PC-D3 | Coral Mile | 50 | 239250 | (312.5, -1410) → (312.5, -1154.8) → (-625, -1154.8) → (-625, -1410) → (312.5, -1410) |
| PC-D4 | Tideworks | 35 | 79750 | (625, -1410) → (625, -1154.8) → (312.5, -1154.8) → (312.5, -1410) → (625, -1410) |
| VT-D1 | Canopy Park | 38 | 112000 | (1730, 60) → (1730, 220) → (1030, 220) → (1030, 60) → (1730, 60) |
| VT-D2 | Charter Square | 32 | 58520 | (1730, -130) → (1730, 60) → (1422, 60) → (1422, -130) → (1730, -130) |
| VT-D3 | Junction Heights | 42 | 74480 | (1422, -130) → (1422, 60) → (1030, 60) → (1030, -130) → (1422, -130) |
| VT-D4 | Foundry Belt | 28 | 105000 | (1730, -280) → (1730, -130) → (1030, -130) → (1030, -280) → (1730, -280) |
| RS-D1 | Piazza Aurea | 32 | 71250 | (-537.5, 1157) → (-537.5, 1385) → (-850, 1385) → (-850, 1157) → (-537.5, 1157) |
| RS-D2 | Forum Hill | 25 | 71250 | (-225, 1157) → (-225, 1385) → (-537.5, 1385) → (-537.5, 1157) → (-225, 1157) |
| RS-D3 | Olive Steps | 28 | 53750 | (-537.5, 985) → (-537.5, 1157) → (-850, 1157) → (-850, 985) → (-537.5, 985) |
| RS-D4 | Kilnside | 20 | 53750 | (-225, 985) → (-225, 1157) → (-537.5, 1157) → (-537.5, 985) → (-225, 985) |
| SU-D1 | Mirage Row | 28 | 57040 | (-1416, -410) → (-1416, -100) → (-1600, -100) → (-1600, -410) → (-1416, -410) |
| SU-D2 | Mesa Gardens | 22 | 43200 | (-1200, -300) → (-1200, -100) → (-1416, -100) → (-1416, -300) → (-1200, -300) |
| SU-D3 | Meridian Center | 20 | 23760 | (-1200, -410) → (-1200, -300) → (-1416, -300) → (-1416, -410) → (-1200, -410) |
| SU-D4 | Cinder Flats | 15 | 76000 | (-1200, -600) → (-1200, -410) → (-1600, -410) → (-1600, -600) → (-1200, -600) |

| Exclusive sampled land use | Area m² |
| --- | --- |
| Mixed native woodland | 2278550 |
| Protected ridge forest | 749675 |
| Summit scrub / exposed basalt | 422275 |
| Leeward woodland and dry grass | 796750 |
| Managed countryside / orchards | 1541875 |
| Beach / coastal strand | 1056875 |
| Rocky coast / cliff reserve | 75775 |
| Lake riparian buffer | 175300 |
| Urban gardens and development | 939550 |
| Street / path corridors | 473800 |
| National institutional campuses | 356725 |
| Golf and managed recreation | 403350 |
| Inland water | 639350 |
| Placed shell footprints | 90025 |

**Waterways and environmental regions.** The Great Lake receives Crown River and Cascade River; Emerald River carries the lake outflow to the ocean at Emerald Bay. Puerto River and Avista Creek drain independent upland catchments. Palm Canal is a managed urban canal with reserved tidal drainage culverts, not an inexplicably dead-ended natural river. Each channel has authored monotonically descending target water elevations; local terrain blending and water depth are a construction baseline, not runtime hydraulic simulation. The full coastline, channel vertices, lake ring, sampled terrain and land cover are provided in the engineering bundle.

| Waterway | Width m | Direction | Vertices (E,N) |
| --- | --- | --- | --- |
| Crown River | 5 | mountain to Great Lake | (-310, 630) → (-370, 340) → (-250, 80) → (-213.737, -110.38) |
| Cascade River | 6 | mountain to Great Lake | (410, 650) → (490, 390) → (350, 160) → (242.1, -119.559) |
| Emerald River | 8 | Great Lake to Emerald Bay | (529.971, -428.184) → (730, -410) → (930, -510) → (1160, -650) → (1450, -660) → (1760, -740) → (1845.464, -806.472) |
| Puerto River | 5 | uplands to ocean | (350, 880) → (640, 1120) → (950, 1350) → (977.985, 1429.089) |
| Avista Creek | 4 | uplands to ocean | (-650, 430) → (-910, 210) → (-1260, 80) → (-1650, 30) → (-1838.603, 38.705) |
| Palm Canal | 12 | Managed urban drainage canal; tidal outfalls to coast via culverts, not an open river continuation; culvert grade design pending | (-625, -1168) → (-62.5, -1176.8) → (312.5, -1154.8) → (625, -1190) |

<a id="sec-8-3"></a>
### 8.3. Route 1, street layout and pedestrian navigation

Route 1 (Paradise Highway) is a single continuous 8,898.93 m measured closed ring, nominal 16 m corridor. No duplicate city frontage segments are built over its mainline. Every city connects directly to Route 1. Streets and paths have stable route IDs independent of names and a named display identity. Use two-way walking navigation on designed public paths, crossings and sidewalks; no vehicles are required for current gameplay. Build roads with pavement, sidewalks, drainage, signed junctions and vegetation setback appropriate to context. Route 1 reserves highway cross-section while pedestrian travel remains current scope. Indoor/controlled access links use existing authorization; a geometric connection never grants entry. Three duplicate frontage IDs are retired aliases of R1 (VT, RS, SU); preserve migration records.

Paradise City: long coast-parallel Ocean Drive, Coral Avenue, Paradise Boulevard, Palm Avenue and Civic Boulevard form a coastal grid with canal crossings and contrasting shaded cross streets. Coral Beachwalk links the strand; Palmera: compact rail/industrial blocks organized by Ventura Boulevard, Station Street, Market Street, Depot Street, Foundry Road and service alleys with warm brick and concrete. Puerto: terraced Rockstone Boulevard, Forum Avenue, Crown Boulevard, Aurea Street, Capitol Terrace, Via Claudia/Via Aurea/Via Flavia provide radial/civic and old-town circulation. Avista: resort-led Avenida Espejismo with cross avenues and Paseo de las Luces, Spanish-influenced street names and shaded low-water landscapes. Named alley and trail links provide alternate public walking routes without duplicating a street. Each city has eight new mid-block links (four pedestrian/service alleys and four footpaths); four additional interurban/outlying trails connect to the original lake/ridge/shore system. 106 public road/path records form one geometric connected component. 164 addressed shells have separate geometric entry link records. Campus walk records are separate internal route identities. Entries reserve the approach to a door, not an authorization grant or room reveal.

| Route ID | Name | Local region | Kind | Width m | Length m | Centerline vertices (E,N) |
| --- | --- | --- | --- | --- | --- | --- |
| R1 | Paradise Highway | national | road | 16 | 8898.93 | (0, -970) → (510, -970) → (880, -1040) → (1170, -900) → (1350, -650) → (1030, -280) → (1030, -110) → (1030, 220) → (1280, 470) → (1280, 770) → (1050, 1010) → (700, 1110) → (250, 1200) → (-225, 985) → (-540, 985) → (-850, 985) → (-1100, 890) → (-1370, 680) → (-1480, 400) → (-1200, -100) → (-1200, -350) → (-1200, -600) → (-1080, -880) → (-850, -1050) → (-625, -970) → (0, -970) |
| PC-Ocean Drive | Ocean Drive | PC | road | 18 | 1250.2 | (-625, -1366) → (62.5, -1355) → (625, -1366) |
| PC-Coral Avenue | Coral Avenue | PC | road | 16 | 1250.2 | (-625, -1300) → (62.5, -1289) → (625, -1300) |
| PC-Paradise Boulevard | Paradise Boulevard | PC | road | 24 | 1250.2 | (-625, -1225.2) → (62.5, -1214.2) → (625, -1225.2) |
| PC-Palm Avenue | Palm Avenue | PC | road | 16 | 1250.0 | (-625, -1093.2) → (62.5, -1093.2) → (625, -1093.2) |
| PC-Civic Boulevard | Civic Boulevard | PC | road | 16 | 1250.0 | (-625, -1027.2) → (62.5, -1027.2) → (625, -1027.2) |
| PC-Cross 1 | Banyan Street | PC | road | 12 | 399.43 | (-581.25, -1366) → (-550, -1225.2) → (-550, -1027.2) → (-550, -970) |
| PC-Cross 2 | Hibiscus Avenue | PC | road | 12 | 399.43 | (-443.75, -1366) → (-412.5, -1225.2) → (-412.5, -1027.2) → (-412.5, -970) |
| PC-Cross 3 | Plumeria Street | PC | road | 12 | 399.43 | (-306.25, -1366) → (-275, -1225.2) → (-275, -1027.2) → (-275, -970) |
| PC-Cross 4 | Seagrape Lane | PC | road | 12 | 399.43 | (-168.75, -1366) → (-137.5, -1225.2) → (-137.5, -1027.2) → (-137.5, -970) |
| PC-Cross 5 | Bougainvillea Street | PC | road | 12 | 399.43 | (-31.25, -1366) → (0, -1225.2) → (0, -1027.2) → (0, -970) |
| PC-Cross 6 | Frangipani Avenue | PC | road | 12 | 399.43 | (118.75, -1366) → (150, -1225.2) → (150, -1027.2) → (150, -970) |
| PC-Cross 7 | Palm Court Avenue | PC | road | 12 | 399.43 | (281.25, -1366) → (312.5, -1225.2) → (312.5, -1027.2) → (312.5, -970) |
| PC-Cross 8 | Marina Avenue | PC | road | 12 | 399.43 | (431.25, -1366) → (462.5, -1225.2) → (462.5, -1027.2) → (462.5, -970) |
| PC-Cross 9 | Trade Wind Avenue | PC | road | 12 | 399.43 | (543.75, -1366) → (575, -1225.2) → (575, -1027.2) → (575, -970) |
| PC-Beachwalk | Coral Beachwalk | PC | road | 5 | 1250.0 | (-625, -1394.6) → (625, -1394.6) |
| PC-Paradiso Avenue | Paradiso Avenue | PC | road | 18 | 424.6 | (0, -1394.6) → (0, -970) |
| PC-Harbor Road | Harbor Road | PC | road | 16 | 396.0 | (575, -1366) → (575, -970) |
| PC-Route 1 frontage | Harbor Link | PC | road | 16 | 115.0 | (510, -970) → (625, -970) |
| VT-Depot Street | Depot Street | VT | road | 12 | 700.0 | (1030, -230) → (1730, -230) |
| VT-Foundry Road | Foundry Road | VT | road | 16 | 700.0 | (1030, -130) → (1730, -130) |
| VT-Police Row | Station Street | VT | road | 10 | 700.0 | (1030, -40) → (1730, -40) |
| VT-Ventura Boulevard | Ventura Boulevard | VT | road | 18 | 700.0 | (1030, 60) → (1730, 60) |
| VT-Garden Street | Garden Street | VT | road | 10 | 700.0 | (1030, 150) → (1730, 150) |
| VT-Market Street | Market Street | VT | road | 10 | 380.0 | (1100, -230) → (1100, 150) |
| VT-Brick Lane | Brick Lane | VT | road | 10 | 380.0 | (1191, -230) → (1191, 150) |
| VT-Fountain Court south | Fountain Court | VT | road | 8 | 100.0 | (1303, -230) → (1303, -130) |
| VT-Fountain Court north | Fountain Court | VT | road | 8 | 90.0 | (1303, 60) → (1303, 150) |
| VT-Charter Avenue | Charter Avenue | VT | road | 12 | 380.0 | (1422, -230) → (1422, 150) |
| VT-Canopy Avenue | Canopy Avenue | VT | road | 12 | 380.0 | (1534, -230) → (1534, 150) |
| VT-Riverside Drive | Riverside Drive | VT | road | 12 | 380.0 | (1646, -230) → (1646, 150) |
| RS-Rockstone Boulevard | Rockstone Boulevard | RS | road | 22 | 386.11 | (-550, 985) → (-537.5, 1157) → (-568.75, 1253) → (-556.25, 1365) |
| RS-Crown Boulevard | Crown Boulevard | RS | road | 18 | 625.0 | (-850, 1157) → (-225, 1157) |
| RS-Forum Avenue | Forum Avenue | RS | road | 16 | 344.81 | (-568.75, 1253) → (-381.25, 1273) → (-225, 1273) |
| RS-Heritage Avenue | Heritage Avenue | RS | road | 10 | 295.91 | (-850, 1345) → (-568.75, 1253) |
| RS-Aurea Street | Aurea Street | RS | road | 10 | 281.51 | (-850, 1265) → (-568.75, 1253) |
| RS-Republic Street | Republic Street | RS | road | 10 | 291.34 | (-850, 1177) → (-568.75, 1253) |
| RS-Constitution Avenue | Constitution Avenue | RS | road | 18 | 208.0 | (-381.25, 1157) → (-381.25, 1365) |
| RS-Terrace Drive | Terrace Drive | RS | road | 12 | 626.89 | (-850, 1057) → (-693.75, 1073) → (-550, 1057) → (-381.25, 1065) → (-225, 1065) |
| RS-Local 0.15 | Magnolia Lane | RS | road | 10 | 100.0 | (-756.25, 1057) → (-756.25, 1157) |
| RS-Local 0.32 | Laurel Street | RS | road | 10 | 100.0 | (-650, 1057) → (-650, 1157) |
| RS-Local 0.65 | Cypress Street | RS | road | 10 | 100.0 | (-443.75, 1057) → (-443.75, 1157) |
| RS-Local 0.87 | Kiln Road | RS | road | 10 | 100.0 | (-306.25, 1057) → (-306.25, 1157) |
| RS-Historic 0.12 | Via Claudia | RS | road | 8 | 176.0 | (-775, 1177) → (-775, 1353) |
| RS-Historic 0.25 | Via Aurea | RS | road | 8 | 176.0 | (-693.75, 1177) → (-693.75, 1353) |
| RS-Historic 0.36 | Via Flavia | RS | road | 8 | 176.0 | (-625, 1177) → (-625, 1353) |
| RS-North link | Capitol Terrace | RS | road | 10 | 550.18 | (-775, 1353) → (-381.25, 1365) → (-225, 1365) |
| RS-South link | South Gate Road | RS | road | 12 | 72.0 | (-550, 985) → (-550, 1057) |
| SU-Mirage Boulevard | Avenida Espejismo | SU | road | 26 | 500.0 | (-1416, -600) → (-1416, -100) |
| SU-Neon Walk | Paseo de las Luces | SU | road | 15 | 164.0 | (-1580, -235) → (-1416, -235) |
| SU-Cinder Road | Camino del Cobre | SU | road | 16 | 380.0 | (-1580, -520) → (-1200, -520) |
| SU-Meridian Boulevard | Avenida Meridiana | SU | road | 18 | 380.0 | (-1580, -410) → (-1200, -410) |
| SU-Sunset Avenue | Avenida del Ocaso | SU | road | 18 | 380.0 | (-1580, -300) → (-1200, -300) |
| SU-Mesa Avenue | Avenida de la Mesa | SU | road | 14 | 380.0 | (-1580, -170) → (-1200, -170) |
| SU-Local 0.05 | Calle Sol | SU | road | 10 | 350.0 | (-1580, -520) → (-1580, -170) |
| SU-Local 0.24 | Calle Luna | SU | road | 10 | 350.0 | (-1504, -520) → (-1504, -170) |
| SU-Local 0.66 | Calle Palma | SU | road | 10 | 350.0 | (-1336, -520) → (-1336, -170) |
| SU-Local 0.83 | Calle Olivo | SU | road | 10 | 350.0 | (-1268, -520) → (-1268, -170) |
| South Lake Trail | South Lake Trail | national | trail | 3 | 149.82 | (0, -970) → (0, -820.18) |
| East Lake Trail | East Lake Trail | national | trail | 3 | 576.06 | (1030, -110) → (800, -110) → (550, -240) → (496.975, -276.337) |
| West Lake Trail | West Lake Trail | national | trail | 3 | 658.44 | (-1200, -350) → (-900, -350) → (-600, -420) → (-549.72, -423.181) |
| Crown Ridge Trail | Crown Ridge Trail | national | trail | 3 | 693.15 | (-540, 985) → (-350, 800) → (-180, 650) → (0, 560) |
| Lake circuit | Great Lake Loop | national | trail | 3 | 2948.63 | Closed lake loop; full sampled curve in street_and_path_register.csv (Lake circuit) |
| Military access | Fort Ridge Road | national | road | 8 | 250.0 | (-1370, 680) → (-1120, 680) |
| Prison access | West Ridge Road | national | road | 8 | 100.0 | (-1200, -100) → (-1100, -100) |
| Golf access | Sunset Links Road | national | road | 8 | 11.98 | (-1080, -880) → (-1087.623, -889.246) |
| ACCESS-OP-058 | Moonwash Lane | PC | trail | 3 | 99.4 | (-220, -1394.6) → (-220, -1494) |
| ACCESS-OP-059 | Breakwater Lane | PC | trail | 3 | 100.4 | (-80, -1394.6) → (-80, -1495) |
| ACCESS-OP-060 | Westwind Lane | SU | trail | 3 | 121.0 | (-1580, -300) → (-1701, -300) |
| ACCESS-OP-061 | Cloudroot Spur | RS | trail | 3 | 25.0 | (-350, 800) → (-325, 800) |
| PC-AL-01 | Hala Lane | PC | alley | 4 | 66.0 | (-400.51, -1093.2) → (-400.51, -1027.2) |
| PC-AL-02 | Orchid Passage | PC | trail | 3 | 66.0 | (-498.724, -1027.2) → (-498.724, -1093.2) |
| PC-AL-03 | Coral Mews | PC | alley | 4 | 66.0 | (625, -1027.2) → (625, -1093.2) |
| PC-AL-04 | Seabreeze Alley | PC | trail | 3 | 66.0 | (484.375, -1093.2) → (484.375, -1027.2) |
| PC-AL-05 | Banyan Walk | PC | alley | 4 | 74.8 | (132.812, -1290.375) → (132.812, -1215.575) |
| PC-AL-06 | Gardenia Passage | PC | trail | 3 | 74.8 | (-540.816, -1223.853) → (-540.816, -1298.653) |
| PC-AL-07 | Marina Service Lane | PC | alley | 4 | 100.38 | (329.688, -1294.225) → (330.056, -1394.6) |
| PC-AL-08 | Palm Grove Walk | PC | trail | 3 | 74.8 | (343.75, -1219.7) → (343.75, -1294.5) |
| VT-AL-01 | Mill Alley | VT | alley | 4 | 90.0 | (1282, 150) → (1282, 60) |
| VT-AL-02 | Boiler Lane | VT | trail | 3 | 90.0 | (1044, 150) → (1044, 60) |
| VT-AL-03 | Press Yard Lane | VT | alley | 4 | 100.0 | (1506, 60) → (1506, -40) |
| VT-AL-04 | Foundry Mews | VT | trail | 3 | 90.0 | (1478, -40) → (1478, -130) |
| VT-AL-05 | Railway Walk | VT | alley | 4 | 100.0 | (1394, 60) → (1394, -40) |
| VT-AL-06 | Spindle Passage | VT | trail | 3 | 100.0 | (1142, 60) → (1142, -40) |
| VT-AL-07 | Workshop Lane | VT | alley | 4 | 100.0 | (1366, -230) → (1366, -130) |
| VT-AL-08 | Depot Cut | VT | trail | 3 | 100.0 | (1254, -230) → (1254, -130) |
| RS-AL-01 | Via del Pozzo | RS | alley | 4 | 70.24 | (-625, 1221) → (-555.357, 1211.857) |
| RS-AL-02 | Cypress Alley | RS | trail | 3 | 57.28 | (-760.938, 1353.429) → (-729.464, 1305.571) |
| RS-AL-03 | Mason Court | RS | alley | 4 | 56.89 | (-381.25, 1216.429) → (-395.673, 1271.462) |
| RS-AL-04 | Via della Scala | RS | trail | 3 | 44.32 | (-423.438, 1363.714) → (-381.25, 1350.143) |
| RS-AL-05 | Laurel Walk | RS | alley | 4 | 66.72 | (-807.386, 1157) → (-756.25, 1114.143) |
| RS-AL-06 | Portico Passage | RS | trail | 3 | 70.2 | (-607.5, 1063.4) → (-546.875, 1028) |
| RS-AL-07 | Stone Arch Lane | RS | alley | 4 | 64.04 | (-540.625, 1114) → (-507.812, 1059) |
| RS-AL-08 | Magnolia Steps | RS | trail | 3 | 92.0 | (-267.614, 1157) → (-267.614, 1065) |
| SU-AL-01 | Callejón del Sol | SU | alley | 4 | 76.0 | (-1580, -366) → (-1504, -366) |
| SU-AL-02 | Callejón del Cobre | SU | trail | 3 | 110.0 | (-1439.259, -410) → (-1439.259, -300) |
| SU-AL-03 | Pasaje de la Palma | SU | alley | 4 | 68.0 | (-1268, -226) → (-1336, -226) |
| SU-AL-04 | Pasaje del Laurel | SU | trail | 3 | 68.0 | (-1268, -282) → (-1336, -282) |
| SU-AL-05 | Paseo de la Fuente | SU | alley | 4 | 110.0 | (-1340.741, -300) → (-1340.741, -410) |
| SU-AL-06 | Senda del Olivo | SU | trail | 3 | 110.0 | (-1382.963, -300) → (-1382.963, -410) |
| SU-AL-07 | Callejón de la Mesa | SU | alley | 4 | 110.0 | (-1551.852, -410) → (-1551.852, -520) |
| SU-AL-08 | Pasaje del Mercado | SU | trail | 3 | 110.0 | (-1340.741, -520) → (-1340.741, -410) |
| TR-PC-01 | South Point Coast Trail | PC | trail | 3 | 507.46 | (-625, -1394.6) → (-625, -1460) → (-520, -1510) → (-400, -1540) → (-300, -1470) → (-220, -1470) |
| TR-VT-01 | Emerald Greenway | VT | trail | 3 | 499.74 | (1030, -280) → (1100, -340) → (1180, -400) → (1260, -470) → (1350, -650) |
| TR-RS-01 | Crown Saddle Trail | RS | trail | 3 | 717.28 | (0, 560) → (85, 460) → (140, 290) → (195, 80) → (251.555, -101.677) |
| TR-SU-02 | Cinder Path | SU | trail | 3 | 283.85 | (-1200, -600) → (-1270, -650) → (-1360, -700) → (-1450, -730) |

**Bridge/crossing reservations.** Each centerline-waterway intersection must have a physically traversable authorized deck or culvert as appropriate. No ford assumed.

| ID | Street | Waterway | E | N | Structure |
| --- | --- | --- | --- | --- | --- |
| BR-01 | Paradise Highway | Emerald River | 1345.397 | -656.393 | bridge reservation |
| BR-02 | Paradise Highway | Puerto River | 642.123 | 1121.575 | bridge reservation |
| BR-03 | Paradise Highway | Avista Creek | -1298.067 | 75.12 | culvert reservation |
| BR-04 | Banyan Street | Palm Canal | -550.0 | -1169.173 | bridge reservation |
| BR-05 | Hibiscus Avenue | Palm Canal | -412.5 | -1171.324 | bridge reservation |
| BR-06 | Plumeria Street | Palm Canal | -275.0 | -1173.476 | bridge reservation |
| BR-07 | Seagrape Lane | Palm Canal | -137.5 | -1175.627 | bridge reservation |
| BR-08 | Bougainvillea Street | Palm Canal | 0.0 | -1173.133 | bridge reservation |
| BR-09 | Frangipani Avenue | Palm Canal | 150.0 | -1164.333 | bridge reservation |
| BR-10 | Palm Court Avenue | Palm Canal | 312.5 | -1154.8 | bridge reservation |
| BR-11 | Marina Avenue | Palm Canal | 462.5 | -1171.696 | bridge reservation |
| BR-12 | Trade Wind Avenue | Palm Canal | 575.0 | -1184.368 | bridge reservation |
| BR-13 | Paradiso Avenue | Palm Canal | 0.0 | -1173.133 | bridge reservation |
| BR-14 | Harbor Road | Palm Canal | 575.0 | -1184.368 | bridge reservation |
| BR-15 | Great Lake Loop | Crown River | -217.498 | -90.635 | bridge reservation |
| BR-16 | Great Lake Loop | Cascade River | 249.306 | -100.889 | bridge reservation |
| BR-17 | Great Lake Loop | Emerald River | 549.909 | -426.372 | bridge reservation |
| BR-18 | Crown Saddle Trail | Cascade River | 250.415 | -98.015 | bridge reservation |

<a id="sec-8-4"></a>
### 8.4. Environmental detail, landscape, architectural identity

Every leftover urban polygon is an explicit landscape/service reservation, not an unspecified field of redundant buildings. Author each as a functional block: residential gardens and courts, retail courtyards/pocket plazas, civic forecourts, service aprons and planted drainage, industrial staging and dry-side courtyards. Assign 184 urban open-space vector blocks and 184 environmental cluster anchors from the reference registers. No instance is added to an ownable interior by the environmental pass. Use scaled dense tropical detail at important sight lines and stable medium-scale repeats for vegetation; avoid redundant objects, collisions, inaccessible decorative façades and obstruction of walking corridors.

| County | Architectural and environmental language |
|---|---|
| Tropica | Vernacular tropical modern, pastel Art Deco, palm-lined boulevards, low masonry, planted courtyards, flowering vines, shaded lanai, coastal dune/strand, salt-resistant fixtures. |
| Palmera | Industrial brick and concrete, plantation-era porch houses, weathered corrugated roofing, loading aprons, rain trees, gutter channels, shaded bench niches and masonry workshops. |
| Puerto | Southern American courtyards and Roman-inspired civic forms, basalt masonry, arches, terracotta, magnolias/cypress, colonnades, stepped gardens, planted retaining walls and formal plazas. |
| Avista | Hispanic-influenced low-rise tropical dryland architecture, shaded arcade, pale stucco, terra-cotta, date palms, drought-tolerant shrubs, shaded plaza courts and resort avenues. |

Off-road regions have native woodland, riparian buffers, summit exposed basalt, dry grassland, orchards and walking routes. Fishing access is on physically safe shore/bank anchors. Hunting access uses Crown Ridge uplands and the permitted service contract. No hunting in downtown or institutional grounds by default; final habitat and access polygons must pass gameplay checks. Keep public seating and rest anchors separate from owned safehouses. Weather, terrain, foliage and signage use original art and existing world state; no new temperature, weather-injury, flooding or vehicle system is implied.

<a id="sec-8-5"></a>
### 8.5. Property catalog, floor plans and economic configuration

Exactly 70 curated private title/lease opportunities: 22 Tropica, 24 Palmera, 13 Puerto, 11 Avista. The player does not receive 70 properties or guaranteed concurrent availability; canonical seller, tenancy, authority and purchase/lease terms apply. Separate title from existing business, stock, furnishings and tenant rights. Hotels are two separate twelve-room building titles, apartments each six units, casino/nightclub one commercial opportunity; flagship remains NPC-operated per §4.21. Underground entries serve nine fictional dry decommissioned lower-level premises, six residences/three warehouse shells. They are not live sewage pipes; full lower-level excavation, vertical portal elevation, waterproofing, drainage, collision and navmesh require engineering. Use the surface entry polygon independently of underground floor-plan dimensions. No real-world location or executable escape geometry is implied.

All player-ownable shells are empty authoring layouts, with configurable room zones and no preplaced furniture, stock, cash, weapons, alarm devices or cameras. Existing GDD playable starter/owned residence and casino scenarios are provisioned by canonical scenario state and owner customization rather than baking objects into the template. Beds, wardrobes, eligible storage, retail shelves, checkouts, displays, ATM, alarm, CCTV and local recorder follow §§4.2, 4.3 and 4.20; no surveillance in private sleep/treatment/changing zones. Local deletion does not erase collected evidence. Doors enforce authorized access. A building's title gives no automatic access to tenants' personal inventories.

**Economy.** All 70 titles use the existing §4.6.10.1 base classes and §4.6.6 Bills. Prices below are in fictional whole dollars, title quote at condition 100/stigma 0, tax exempt and Checking-only. Condition/stigma appraisal remains existing §4.2.2. The reference total is $1,000,000 across 70 curated titles (not liquid market value or simultaneous purchase guarantee). The smallest compact houses are $4,500, standard homes $9,000, larger homes $20,000, standard commercial $22,000 and large commercial $45,000. Bills remain $45/$85/$175/$220/$400 per week. The authored transferable Coral Room Casino & Club begins with the $700/week commercial lease pathway; $22,000 title is a reference only for a separately eligible title scenario. No whole-building lease offered by default for the two apartment titles; independently priced unit tenancies and occupancy are the intended operation.

**Explicit map-specific apartment override.** Only the authored individual apartment rentals in the unit register override the $180 default compact weekly rent. Lowest eligible unit offers are $50, $75, $85 and $100 weekly; higher tiers $120, $180, $220 and $300 remain available where configured. 272 apartment/duplex unit records, including 102 units configured at $50–100 (not 102 vacancies). Rent is weekly, all normal utilities included, no additional tenant Bills unless the existing commercial exception applies. Each owned six-unit apartment building's initial offers are $50/75/75/85/100/100 per week, total $485 at full paid occupancy, versus $220 owner Bills before repair and vacancies; separate building title $22,000. No guarantee of occupancy or profit. On five $240 shifts, historical GDD benchmark $1,130 take-home and $189 food budget, a $50 unit leaves $891 and $100 unit leaves $841 before other expenses. Do not adjust wages, food, tax, rent grace, account access, leases already signed, loan terms or population to compensate. Vacancy competition and funding remain real. The current 500 residents retain their allocations; unit/bed count is a capacity reservation rather than additional people.

| ID | County / district | Name / street address | Shell SW E,N | W×D m / floors / units | Class | Base title | Weekly whole lease | Owner Bills |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| OP-001 | Tropica / Palmhaven | Plumeria House / 101 Civic Boulevard, Paradise City, Tropica | (-344, -1053) | 14×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-002 | Tropica / Palmhaven | Trade Wind Bungalow / 103 Plumeria Street, Paradise City, Tropica | (-264, -1119) | 15×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-003 | Tropica / Palmhaven | Blue Ginger Villa / 103 Civic Boulevard, Paradise City, Tropica | (-326, -1053) | 16×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-004 | Tropica / Palmhaven | Saltair Ranch / 110 Plumeria Street, Paradise City, Tropica | (-300, -1015) | 14×13 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-005 | Tropica / Palmhaven | Palm Court House / 105 Civic Boulevard, Paradise City, Tropica | (-240, -1056) | 15×13 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-006 | Palmera / Canopy Park | Rainbell Cottage / 113 Garden Street, Ventura, Palmera | (1395, 123) | 16×13 / 1 / 1 | large residence | $20,000 | $550 | $175 |
| OP-007 | Palmera / Canopy Park | Breadfruit House / 102 Garden Street, Ventura, Palmera | (1331, 159) | 14×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-008 | Palmera / Canopy Park | Mango Terrace / 101 Garden Street, Ventura, Palmera | (1327, 124) | 15×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-009 | Palmera / Canopy Park | Cane Shade House / 106 Garden Street, Ventura, Palmera | (1347, 159) | 16×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-010 | Palmera / Canopy Park | Garden Terrace House / 114 Charter Avenue, Ventura, Palmera | (1397, 106) | 14×13 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-011 | Puerto / Olive Steps | Terrace Fig House / 102 Laurel Street, Rockstone, Puerto | (-675, 1081) | 15×13 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-012 | Puerto / Olive Steps | Crown Steps Villa / 101 Terrace Drive, Rockstone, Puerto | (-709, 1044) | 16×13 / 1 / 1 | large residence | $20,000 | $550 | $175 |
| OP-013 | Puerto / Olive Steps | Olive Court House / 107 Terrace Drive, Rockstone, Puerto | (-675, 1046) | 14×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-014 | Puerto / Olive Steps | Basalt Court House / 105 Terrace Drive, Rockstone, Puerto | (-691, 1045) | 15×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-015 | Avista / Mesa Gardens | Sunspill Ranch / 109 Avenida de la Mesa, Suerte, Avista | (-1295, -199) | 16×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-016 | Avista / Mesa Gardens | Casa del Cobre / 101 Pasaje de la Palma, Suerte, Avista | (-1291, -217) | 14×13 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-017 | Tropica / Coral Mile | The Sundial Hotel / 107 Coral Avenue, Paradise City, Tropica | (-206, -1331) | 32×24 / 3 / 12 | large commercial | $45,000 | $1,400 | $400 |
| OP-018 | Avista / Mirage Row | Hotel Vista del Sol / 111 Calle Luna, Suerte, Avista | (-1493, -223) | 32×24 / 3 / 12 | large commercial | $45,000 | $1,400 | $400 |
| OP-019 | Tropica / Coral Mile | Harbor Ledger Works / 113 Coral Avenue, Paradise City, Tropica | (-110, -1329) | 24×20 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-020 | Palmera / Junction Heights | Brickworks Warehouse / 108 Station Street, Ventura, Palmera | (1211, -31) | 28×24 / 1 / 0 | large commercial | $45,000 | $1,400 | $400 |
| OP-021 | Puerto / Piazza Aurea | Crown Customs Warehouse / 104 Via Aurea, Rockstone, Puerto | (-735, 1228) | 32×20 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-022 | Tropica / Coral Mile | Coral Court House / 104 Coral Avenue, Paradise City, Tropica | (-218, -1282) | 10×13 / 2 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-023 | Tropica / Coral Mile | Hibiscus Townhouse / 104 Ocean Drive, Paradise City, Tropica | (-150, -1346) | 11×13 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-024 | Tropica / Coral Mile | Seagrape Rowhouse / 110 Coral Avenue, Paradise City, Tropica | (-112, -1280) | 12×13 / 2 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-025 | Palmera / Junction Heights | Market Street House / 100 Station Street, Ventura, Palmera | (1151, -31) | 10×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-026 | Palmera / Junction Heights | Printworks Row / 118 Station Street, Ventura, Palmera | (1287, -31) | 11×12 / 2 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-027 | Palmera / Junction Heights | Bayleaf House / 106 Brick Lane, Ventura, Palmera | (1169, -83) | 12×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-028 | Puerto / Piazza Aurea | Arcade House / 104 Aurea Street, Rockstone, Puerto | (-741, 1269) | 10×13 / 2 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-029 | Puerto / Piazza Aurea | Forum Court House / 107 Via Aurea, Rockstone, Puerto | (-685, 1235) | 11×13 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-030 | Avista / Mirage Row | Casa Espejismo / 115 Calle Luna, Suerte, Avista | (-1493, -195) | 12×13 / 2 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-031 | Avista / Mirage Row | Casa del Sol / 103 Avenida de la Mesa, Suerte, Avista | (-1543, -195) | 10×12 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-032 | Tropica / Tideworks | Bluewater Freight / 125 Coral Avenue, Paradise City, Tropica | (457, -1335) | 28×24 / 1 / 0 | large commercial | $45,000 | $1,400 | $400 |
| OP-033 | Palmera / Foundry Belt | Rainline Works / 106 Charter Avenue, Ventura, Palmera | (1379, -187) | 32×20 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-034 | Palmera / Foundry Belt | Cane Mill Stores / 101 Charter Avenue, Ventura, Palmera | (1433, -217) | 24×24 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-035 | Puerto / Kilnside | Basalt Supply Works / 112 Terrace Drive, Rockstone, Puerto | (-395, 1076) | 28×20 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-036 | Avista / Cinder Flats | Cobre Logistics / 107 Avenida Meridiana, Suerte, Avista | (-1397, -457) | 32×24 / 1 / 0 | large commercial | $45,000 | $1,400 | $400 |
| OP-037 | Tropica / Tideworks | Pier Nine Dispatch / 103 Paradise Boulevard, Paradise City, Tropica | (515, -1259) | 18×16 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-038 | Palmera / Foundry Belt | The Old Scalehouse / 111 Charter Avenue, Ventura, Palmera | (1433, -161) | 22×16 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-039 | Tropica / Coral Mile | Coral Court Cottage / 114 Coral Avenue, Paradise City, Tropica | (-96, -1280) | 10×9 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-040 | Tropica / Coral Mile | Sea Mist Cottage / 102 Seagrape Lane, Paradise City, Tropica | (-164, -1243) | 8×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-041 | Palmera / Junction Heights | Mill Lane Cottage / 102 Brick Lane, Ventura, Palmera | (1171, -96) | 9×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-042 | Palmera / Junction Heights | Cane Yard House / 101 Ventura Boulevard, Ventura, Palmera | (1221, 35) | 10×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-043 | Palmera / Junction Heights | Foundry Cottage / 111 Brick Lane, Ventura, Palmera | (1201, -60) | 8×9 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-044 | Palmera / Junction Heights | Depot House / 103 Ventura Boulevard, Ventura, Palmera | (1235, 36) | 9×9 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-045 | Puerto / Piazza Aurea | Lower Quarry Cottage / 109 Via Aurea, Rockstone, Puerto | (-685, 1267) | 10×9 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-046 | Avista / Mirage Row | Casa Flores / 101 Calle Sol, Suerte, Avista | (-1569, -287) | 8×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-047 | Tropica / Palmhaven | Palmgate Cottage / 109 Plumeria Street, Paradise City, Tropica | (-264, -1014) | 13×11 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-048 | Palmera / Canopy Park | Canopy Park Cottage / 112 Charter Avenue, Ventura, Palmera | (1397, 90) | 14×11 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-049 | Puerto / Olive Steps | Crown Garden Cottage / 100 Laurel Street, Rockstone, Puerto | (-657, 1034) | 12×10 / 1 / 1 | standard residence | $9,000 | $300 | $85 |
| OP-050 | Palmera / Junction Heights | Banyan Court Flats / 115 Brick Lane, Ventura, Palmera | (1201, -3) | 22×18 / 3 / 6 | standard commercial | $22,000 | Separate unit rents | $220 |
| OP-051 | Puerto / Piazza Aurea | Aqueduct Court Apartments / 106 Aurea Street, Rockstone, Puerto | (-727, 1268) | 22×18 / 3 / 6 | standard commercial | $22,000 | Separate unit rents | $220 |
| OP-052 | Tropica / Coral Mile | Marlin Row House / 100 Seagrape Lane, Paradise City, Tropica | (-186, -1346) | 10×11 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-053 | Palmera / Junction Heights | Junction Terrace / 103 Station Street, Ventura, Palmera | (1153, -62) | 11×11 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-054 | Palmera / Junction Heights | Copper Roof House / 101 Brick Lane, Ventura, Palmera | (1201, -106) | 12×11 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-055 | Avista / Mirage Row | Casa del Patio / 100 Callejón del Cobre, Suerte, Avista | (-1463, -325) | 10×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-056 | Palmera / Junction Heights | Morning Tide Chapel / 105 Brick Lane, Ventura, Palmera | (1201, -91) | 22×16 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-057 | Tropica / Coral Mile | Coral Room Casino & Club / 108 Coral Avenue, Paradise City, Tropica | (-186, -1281) | 34×24 / 2 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-058 | Tropica / Coral Mile — outlying county tract | Moon Bay Beach House / 100 Moonwash Lane, Paradise City, Tropica | (-220, -1510) | 15×13 / 1 / 1 | large residence | $20,000 | $550 | $175 |
| OP-059 | Tropica / Coral Mile — outlying county tract | Breakwater Cottage / 100 Breakwater Lane, Paradise City, Tropica | (-80, -1512) | 16×13 / 1 / 1 | large residence | $20,000 | $550 | $175 |
| OP-060 | Avista / Mirage Row — outlying county tract | Westwind Beach Lodge / 100 Westwind Lane, Suerte, Avista | (-1720, -310) | 17×13 / 1 / 1 | large residence | $20,000 | $550 | $175 |
| OP-061 | Puerto / Olive Steps — outlying county tract | Cloudroot Lodge / 101 Cloudroot Spur, Rockstone, Puerto | (-320, 785) | 12×12 / 1 / 1 | large residence | $20,000 | $550 | $175 |
| OP-062 | Tropica / Tideworks | Harbor Lower Residence / 122 Coral Avenue (Lower Level), Paradise City, Tropica | (465, -1285) | 11×9 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-063 | Tropica / Tideworks | Pump Station Annex / 120 Coral Avenue (Lower Level), Paradise City, Tropica | (429, -1285) | 12×9 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-064 | Palmera / Foundry Belt | Mill Annex Residence / 102 Canopy Avenue (Lower Level), Ventura, Palmera | (1515, -193) | 10×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-065 | Palmera / Foundry Belt | Culvert Annex / 104 Canopy Avenue (Lower Level), Ventura, Palmera | (1515, -181) | 11×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-066 | Puerto / Kilnside | Stone Vault Annex / 110 Terrace Drive (Lower Level), Rockstone, Puerto | (-407, 1074) | 12×10 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-067 | Avista / Cinder Flats | Casa del Aljibe / 103 Avenida Meridiana (Lower Level), Suerte, Avista | (-1467, -433) | 10×9 / 1 / 1 | compact residence | $4,500 | $180 | $45 |
| OP-068 | Tropica / Tideworks | Harbor Bonded Store / 128 Coral Avenue (Lower Level), Paradise City, Tropica | (527, -1287) | 28×24 / 1 / 0 | large commercial | $45,000 | $1,400 | $400 |
| OP-069 | Palmera / Foundry Belt | Cane Mill Lower Depot / 106 Canopy Avenue (Lower Level), Ventura, Palmera | (1515, -169) | 32×20 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |
| OP-070 | Avista / Cinder Flats | Aljibe Storage / 101 Avenida Meridiana (Lower Level), Suerte, Avista | (-1479, -433) | 24×24 / 1 / 0 | standard commercial | $22,000 | $700 | $220 |

**Ownable room layouts.** Coordinates below are plan-local (x,y,width,depth) in meters per floor; floor 0 is entry/ground or designated underground level. The geometry register holds placed footprint and access vertices. The plan is an empty functional zoning diagram, not exact structural wall/door geometry.

- **OP-001 — Plumeria House** (surface, placed footprint 14×12 m; entry (-337, -1041) to PC-Civic Boulevard at (-337, -1027.2)): Floor 0 — Entry / living (7, 0, 7, 6), Kitchen / flexible room (0, 0, 7, 6), Bedroom (7, 6, 7, 6), Bath (0, 6, 7, 3), Utility / storage (0, 9, 7, 3).
- **OP-002 — Trade Wind Bungalow** (surface, placed footprint 15×12 m; entry (-264, -1113) to PC-Cross 3 at (-275, -1113)): Floor 0 — Entry / living (0, 0, 7, 6), Kitchen / flexible room (7, 0, 8, 6), Bedroom (0, 6, 7, 6), Bath (7, 6, 8, 3), Utility / storage (7, 9, 8, 3).
- **OP-003 — Blue Ginger Villa** (surface, placed footprint 16×12 m; entry (-318, -1041) to PC-Civic Boulevard at (-318, -1027.2)): Floor 0 — Entry / living (8, 0, 8, 6), Kitchen / flexible room (0, 0, 8, 6), Bedroom (8, 6, 8, 6), Bath (0, 6, 8, 3), Utility / storage (0, 9, 8, 3).
- **OP-004 — Saltair Ranch** (surface, placed footprint 13×14 m; entry (-287, -1008) to PC-Cross 3 at (-275, -1008)): Floor 0 — Entry / living (0, 0, 7, 6), Kitchen / flexible room (7, 0, 7, 6), Bedroom (0, 6, 7, 7), Bath (7, 6, 7, 3), Utility / storage (7, 9, 7, 4).
- **OP-005 — Palm Court House** (surface, placed footprint 13×15 m; entry (-233.5, -1041) to PC-Civic Boulevard at (-233.5, -1027.2)): Floor 0 — Entry / living (8, 0, 7, 6), Kitchen / flexible room (0, 0, 8, 6), Bedroom (8, 6, 7, 7), Bath (0, 6, 8, 3), Utility / storage (0, 9, 8, 4).
- **OP-006 — Rainbell Cottage** (surface, placed footprint 13×16 m; entry (1401.5, 139) to VT-Garden Street at (1401.5, 150)): Floor 0 — Entry / living (0, 0, 8, 6), Kitchen / flexible room (8, 0, 8, 6), Bedroom (0, 6, 8, 7), Bath (8, 6, 8, 3), Utility / storage (8, 9, 8, 4).
- **OP-007 — Breadfruit House** (surface, placed footprint 12×14 m; entry (1337, 159) to VT-Garden Street at (1337, 150)): Floor 0 — Entry / living (7, 0, 7, 6), Kitchen / flexible room (0, 0, 7, 6), Bedroom (7, 6, 7, 6), Bath (0, 6, 7, 3), Utility / storage (0, 9, 7, 3).
- **OP-008 — Mango Terrace** (surface, placed footprint 12×15 m; entry (1333, 139) to VT-Garden Street at (1333, 150)): Floor 0 — Entry / living (0, 0, 7, 6), Kitchen / flexible room (7, 0, 8, 6), Bedroom (0, 6, 7, 6), Bath (7, 6, 8, 3), Utility / storage (7, 9, 8, 3).
- **OP-009 — Cane Shade House** (surface, placed footprint 16×12 m; entry (1355, 159) to VT-Garden Street at (1355, 150)): Floor 0 — Entry / living (8, 0, 8, 6), Kitchen / flexible room (0, 0, 8, 6), Bedroom (8, 6, 8, 6), Bath (0, 6, 8, 3), Utility / storage (0, 9, 8, 3).
- **OP-010 — Garden Terrace House** (surface, placed footprint 14×13 m; entry (1411, 112.5) to VT-Charter Avenue at (1422, 112.5)): Floor 0 — Entry / living (0, 0, 7, 6), Kitchen / flexible room (7, 0, 7, 6), Bedroom (0, 6, 7, 7), Bath (7, 6, 7, 3), Utility / storage (7, 9, 7, 4).
- **OP-011 — Terrace Fig House** (surface, placed footprint 15×13 m; entry (-660, 1087.5) to RS-Local 0.32 at (-650, 1087.5)): Floor 0 — Entry / living (8, 0, 7, 6), Kitchen / flexible room (0, 0, 8, 6), Bedroom (8, 6, 7, 7), Bath (0, 6, 8, 3), Utility / storage (0, 9, 8, 4).
- **OP-012 — Crown Steps Villa** (surface, placed footprint 13×16 m; entry (-702.5, 1060) to RS-Terrace Drive at (-703.727, 1071.978)): Floor 0 — Entry / living (0, 0, 8, 6), Kitchen / flexible room (8, 0, 8, 6), Bedroom (0, 6, 8, 7), Bath (8, 6, 8, 3), Utility / storage (8, 9, 8, 4).
- **OP-013 — Olive Court House** (surface, placed footprint 14×12 m; entry (-668, 1058) to RS-Terrace Drive at (-666.666, 1069.985)): Floor 0 — Entry / living (7, 0, 7, 6), Kitchen / flexible room (0, 0, 7, 6), Bedroom (7, 6, 7, 6), Bath (0, 6, 7, 3), Utility / storage (0, 9, 7, 3).
- **OP-014 — Basalt Court House** (surface, placed footprint 12×15 m; entry (-685, 1060) to RS-Terrace Drive at (-683.678, 1071.879)): Floor 0 — Entry / living (0, 0, 7, 6), Kitchen / flexible room (7, 0, 8, 6), Bedroom (0, 6, 7, 6), Bath (7, 6, 8, 3), Utility / storage (7, 9, 8, 3).
- **OP-015 — Sunspill Ranch** (surface, placed footprint 12×16 m; entry (-1289, -183) to SU-Mesa Avenue at (-1289, -170)): Floor 0 — Entry / living (8, 0, 8, 6), Kitchen / flexible room (0, 0, 8, 6), Bedroom (8, 6, 8, 6), Bath (0, 6, 8, 3), Utility / storage (0, 9, 8, 3).
- **OP-016 — Casa del Cobre** (surface, placed footprint 13×14 m; entry (-1284.5, -217) to SU-AL-03 at (-1284.5, -226)): Floor 0 — Entry / living (0, 0, 7, 6), Kitchen / flexible room (7, 0, 7, 6), Bedroom (0, 6, 7, 7), Bath (7, 6, 7, 3), Utility / storage (7, 9, 7, 4).
- **OP-017 — The Sundial Hotel** (surface, placed footprint 32×24 m; entry (-190, -1307) to PC-Coral Avenue at (-190.223, -1293.044)): Floor 0 — Entry / lobby (16, 0, 16, 24), Service / flexible rooms (0, 0, 16, 24); Floor 1 — Guest unit 1 (22, 0, 10, 11), Guest unit 2 (11, 0, 11, 11), Guest unit 3 (0, 0, 11, 11), Guest unit 4 (22, 13, 10, 11), Guest unit 5 (11, 13, 11, 11), Guest unit 6 (0, 13, 11, 11), Shared corridor / stair landing (0, 11, 32, 2); Floor 2 — Guest unit 7 (22, 0, 10, 11), Guest unit 8 (11, 0, 11, 11), Guest unit 9 (0, 0, 11, 11), Guest unit 10 (22, 13, 10, 11), Guest unit 11 (11, 13, 11, 11), Guest unit 12 (0, 13, 11, 11), Shared corridor / stair landing (0, 11, 32, 2).
- **OP-018 — Hotel Vista del Sol** (surface, placed footprint 32×24 m; entry (-1493, -211) to SU-Local 0.24 at (-1504, -211)): Floor 0 — Entry / lobby (0, 0, 16, 24), Service / flexible rooms (16, 0, 16, 24); Floor 1 — Guest unit 1 (0, 0, 10, 11), Guest unit 2 (10, 0, 11, 11), Guest unit 3 (21, 0, 11, 11), Guest unit 4 (0, 13, 10, 11), Guest unit 5 (10, 13, 11, 11), Guest unit 6 (21, 13, 11, 11), Shared corridor / stair landing (0, 11, 32, 2); Floor 2 — Guest unit 7 (0, 0, 10, 11), Guest unit 8 (10, 0, 11, 11), Guest unit 9 (21, 0, 11, 11), Guest unit 10 (0, 13, 10, 11), Guest unit 11 (10, 13, 11, 11), Guest unit 12 (21, 13, 11, 11), Shared corridor / stair landing (0, 11, 32, 2).
- **OP-019 — Harbor Ledger Works** (surface, placed footprint 20×24 m; entry (-100, -1305) to PC-Coral Avenue at (-100.214, -1291.603)): Floor 0 — Open storage / customizable hall (0, 0, 24, 15), Receiving / loading (12, 15, 12, 5), Office / utility (0, 15, 12, 5).
- **OP-020 — Brickworks Warehouse** (surface, placed footprint 28×24 m; entry (1225, -31) to VT-Police Row at (1225, -40)): Floor 0 — Open storage / customizable hall (0, 0, 28, 19), Receiving / loading (0, 19, 14, 5), Office / utility (14, 19, 14, 5).
- **OP-021 — Crown Customs Warehouse** (surface, placed footprint 32×20 m; entry (-703, 1238) to RS-Historic 0.25 at (-693.75, 1238)): Floor 0 — Open storage / customizable hall (0, 0, 32, 15), Receiving / loading (16, 15, 16, 5), Office / utility (0, 15, 16, 5).
- **OP-022 — Coral Court House** (surface, placed footprint 10×13 m; entry (-213, -1282) to PC-Coral Avenue at (-212.818, -1293.405)): Floor 0 — Entry / living (0, 0, 5, 6), Kitchen / flexible room (5, 0, 5, 6), Bedroom (0, 6, 5, 7), Bath (5, 6, 5, 3), Utility / storage (5, 9, 5, 4); Floor 1 — Landing / flexible space (0, 0, 5, 6), Bedroom (5, 0, 5, 6), Bedroom (0, 6, 5, 7), Bath (5, 6, 5, 3), Utility / storage (5, 9, 5, 4).
- **OP-023 — Hibiscus Townhouse** (surface, placed footprint 11×13 m; entry (-144.5, -1346) to PC-Ocean Drive at (-144.303, -1358.309)): Floor 0 — Entry / living (6, 0, 5, 6), Kitchen / flexible room (0, 0, 6, 6), Bedroom (6, 6, 5, 7), Bath (0, 6, 6, 3), Utility / storage (0, 9, 6, 4).
- **OP-024 — Seagrape Rowhouse** (surface, placed footprint 12×13 m; entry (-106, -1280) to PC-Coral Avenue at (-105.813, -1291.693)): Floor 0 — Entry / living (0, 0, 6, 6), Kitchen / flexible room (6, 0, 6, 6), Bedroom (0, 6, 6, 7), Bath (6, 6, 6, 3), Utility / storage (6, 9, 6, 4); Floor 1 — Landing / flexible space (0, 0, 6, 6), Bedroom (6, 0, 6, 6), Bedroom (0, 6, 6, 7), Bath (6, 6, 6, 3), Utility / storage (6, 9, 6, 4).
- **OP-025 — Market Street House** (surface, placed footprint 10×12 m; entry (1156, -31) to VT-Police Row at (1156, -40)): Floor 0 — Entry / living (5, 0, 5, 6), Kitchen / flexible room (0, 0, 5, 6), Bedroom (5, 6, 5, 6), Bath (0, 6, 5, 3), Utility / storage (0, 9, 5, 3).
- **OP-026 — Printworks Row** (surface, placed footprint 11×12 m; entry (1292.5, -31) to VT-Police Row at (1292.5, -40)): Floor 0 — Entry / living (0, 0, 5, 6), Kitchen / flexible room (5, 0, 6, 6), Bedroom (0, 6, 5, 6), Bath (5, 6, 6, 3), Utility / storage (5, 9, 6, 3); Floor 1 — Landing / flexible space (0, 0, 5, 6), Bedroom (5, 0, 6, 6), Bedroom (0, 6, 5, 6), Bath (5, 6, 6, 3), Utility / storage (5, 9, 6, 3).
- **OP-027 — Bayleaf House** (surface, placed footprint 12×12 m; entry (1181, -77) to VT-Brick Lane at (1191, -77)): Floor 0 — Entry / living (6, 0, 6, 6), Kitchen / flexible room (0, 0, 6, 6), Bedroom (6, 6, 6, 6), Bath (0, 6, 6, 3), Utility / storage (0, 9, 6, 3).
- **OP-028 — Arcade House** (surface, placed footprint 10×13 m; entry (-736, 1269) to RS-Aurea Street at (-736.378, 1260.152)): Floor 0 — Entry / living (0, 0, 5, 6), Kitchen / flexible room (5, 0, 5, 6), Bedroom (0, 6, 5, 7), Bath (5, 6, 5, 3), Utility / storage (5, 9, 5, 4); Floor 1 — Landing / flexible space (0, 0, 5, 6), Bedroom (5, 0, 5, 6), Bedroom (0, 6, 5, 7), Bath (5, 6, 5, 3), Utility / storage (5, 9, 5, 4).
- **OP-029 — Forum Court House** (surface, placed footprint 13×11 m; entry (-685, 1240.5) to RS-Historic 0.25 at (-693.75, 1240.5)): Floor 0 — Entry / living (6, 0, 5, 6), Kitchen / flexible room (0, 0, 6, 6), Bedroom (6, 6, 5, 7), Bath (0, 6, 6, 3), Utility / storage (0, 9, 6, 4).
- **OP-030 — Casa Espejismo** (surface, placed footprint 13×12 m; entry (-1493, -189) to SU-Local 0.24 at (-1504, -189)): Floor 0 — Entry / living (0, 0, 6, 6), Kitchen / flexible room (6, 0, 6, 6), Bedroom (0, 6, 6, 7), Bath (6, 6, 6, 3), Utility / storage (6, 9, 6, 4); Floor 1 — Landing / flexible space (0, 0, 6, 6), Bedroom (6, 0, 6, 6), Bedroom (0, 6, 6, 7), Bath (6, 6, 6, 3), Utility / storage (6, 9, 6, 4).
- **OP-031 — Casa del Sol** (surface, placed footprint 10×12 m; entry (-1538, -183) to SU-Mesa Avenue at (-1538, -170)): Floor 0 — Entry / living (5, 0, 5, 6), Kitchen / flexible room (0, 0, 5, 6), Bedroom (5, 6, 5, 6), Bath (0, 6, 5, 3), Utility / storage (0, 9, 5, 3).
- **OP-032 — Bluewater Freight** (surface, placed footprint 28×24 m; entry (471, -1311) to PC-Coral Avenue at (471.274, -1296.994)): Floor 0 — Open storage / customizable hall (0, 0, 28, 19), Receiving / loading (0, 19, 14, 5), Office / utility (14, 19, 14, 5).
- **OP-033 — Rainline Works** (surface, placed footprint 32×20 m; entry (1411, -177) to VT-Charter Avenue at (1422, -177)): Floor 0 — Open storage / customizable hall (0, 0, 32, 15), Receiving / loading (16, 15, 16, 5), Office / utility (0, 15, 16, 5).
- **OP-034 — Cane Mill Stores** (surface, placed footprint 24×24 m; entry (1433, -205) to VT-Charter Avenue at (1422, -205)): Floor 0 — Open storage / customizable hall (0, 0, 24, 19), Receiving / loading (0, 19, 12, 5), Office / utility (12, 19, 12, 5).
- **OP-035 — Basalt Supply Works** (surface, placed footprint 28×20 m; entry (-381, 1076) to RS-Terrace Drive at (-381, 1065)): Floor 0 — Open storage / customizable hall (0, 0, 28, 15), Receiving / loading (14, 15, 14, 5), Office / utility (0, 15, 14, 5).
- **OP-036 — Cobre Logistics** (surface, placed footprint 24×32 m; entry (-1385, -425) to SU-Meridian Boulevard at (-1385, -410)): Floor 0 — Open storage / customizable hall (0, 0, 32, 19), Receiving / loading (0, 19, 16, 5), Office / utility (16, 19, 16, 5).
- **OP-037 — Pier Nine Dispatch** (surface, placed footprint 16×18 m; entry (523, -1241) to PC-Paradise Boulevard at (523.348, -1223.212)): Floor 0 — Open storage / customizable hall (0, 0, 18, 11), Receiving / loading (9, 11, 9, 5), Office / utility (0, 11, 9, 5).
- **OP-038 — The Old Scalehouse** (surface, placed footprint 22×16 m; entry (1433, -153) to VT-Charter Avenue at (1422, -153)): Floor 0 — Open storage / customizable hall (0, 0, 22, 11), Receiving / loading (0, 11, 11, 5), Office / utility (11, 11, 11, 5).
- **OP-039 — Coral Court Cottage** (surface, placed footprint 10×9 m; entry (-91, -1280) to PC-Coral Avenue at (-90.817, -1291.453)): Floor 0 — Entry / living (5, 0, 5, 4), Kitchen / flexible room (0, 0, 5, 4), Bedroom (5, 4, 5, 5), Bath (0, 4, 5, 2), Utility / storage (0, 6, 5, 3).
- **OP-040 — Sea Mist Cottage** (surface, placed footprint 10×8 m; entry (-154, -1239) to PC-Cross 4 at (-141.194, -1241.842)): Floor 0 — Entry / living (0, 0, 4, 5), Kitchen / flexible room (4, 0, 4, 5), Bedroom (0, 5, 4, 5), Bath (4, 5, 4, 2), Utility / storage (4, 7, 4, 3).
- **OP-041 — Mill Lane Cottage** (surface, placed footprint 10×9 m; entry (1181, -91.5) to VT-Brick Lane at (1191, -91.5)): Floor 0 — Entry / living (5, 0, 4, 5), Kitchen / flexible room (0, 0, 5, 5), Bedroom (5, 5, 4, 5), Bath (0, 5, 5, 2), Utility / storage (0, 7, 5, 3).
- **OP-042 — Cane Yard House** (surface, placed footprint 10×10 m; entry (1226, 45) to VT-Ventura Boulevard at (1226, 60)): Floor 0 — Entry / living (0, 0, 5, 5), Kitchen / flexible room (5, 0, 5, 5), Bedroom (0, 5, 5, 5), Bath (5, 5, 5, 2), Utility / storage (5, 7, 5, 3).
- **OP-043 — Foundry Cottage** (surface, placed footprint 8×9 m; entry (1201, -55.5) to VT-Brick Lane at (1191, -55.5)): Floor 0 — Entry / living (4, 0, 4, 4), Kitchen / flexible room (0, 0, 4, 4), Bedroom (4, 4, 4, 5), Bath (0, 4, 4, 2), Utility / storage (0, 6, 4, 3).
- **OP-044 — Depot House** (surface, placed footprint 9×9 m; entry (1239.5, 45) to VT-Ventura Boulevard at (1239.5, 60)): Floor 0 — Entry / living (0, 0, 4, 4), Kitchen / flexible room (4, 0, 5, 4), Bedroom (0, 4, 4, 5), Bath (4, 4, 5, 2), Utility / storage (4, 6, 5, 3).
- **OP-045 — Lower Quarry Cottage** (surface, placed footprint 10×9 m; entry (-685, 1271.5) to RS-Historic 0.25 at (-693.75, 1271.5)): Floor 0 — Entry / living (5, 0, 5, 4), Kitchen / flexible room (0, 0, 5, 4), Bedroom (5, 4, 5, 5), Bath (0, 4, 5, 2), Utility / storage (0, 6, 5, 3).
- **OP-046 — Casa Flores** (surface, placed footprint 8×10 m; entry (-1569, -282) to SU-Local 0.05 at (-1580, -282)): Floor 0 — Entry / living (0, 0, 4, 5), Kitchen / flexible room (4, 0, 4, 5), Bedroom (0, 5, 4, 5), Bath (4, 5, 4, 2), Utility / storage (4, 7, 4, 3).
- **OP-047 — Palmgate Cottage** (surface, placed footprint 13×11 m; entry (-264, -1008.5) to PC-Cross 3 at (-275, -1008.5)): Floor 0 — Entry / living (7, 0, 6, 5), Kitchen / flexible room (0, 0, 7, 5), Bedroom (7, 5, 6, 6), Bath (0, 5, 7, 2), Utility / storage (0, 7, 7, 4).
- **OP-048 — Canopy Park Cottage** (surface, placed footprint 14×11 m; entry (1411, 95.5) to VT-Charter Avenue at (1422, 95.5)): Floor 0 — Entry / living (0, 0, 7, 5), Kitchen / flexible room (7, 0, 7, 5), Bedroom (0, 5, 7, 6), Bath (7, 5, 7, 2), Utility / storage (7, 7, 7, 4).
- **OP-049 — Crown Garden Cottage** (surface, placed footprint 10×12 m; entry (-652, 1046) to RS-Local 0.32 at (-650, 1057)): Floor 0 — Entry / living (6, 0, 6, 5), Kitchen / flexible room (0, 0, 6, 5), Bedroom (6, 5, 6, 5), Bath (0, 5, 6, 2), Utility / storage (0, 7, 6, 3).
- **OP-050 — Banyan Court Flats** (surface, placed footprint 22×18 m; entry (1201, 6) to VT-Brick Lane at (1191, 6)): Floor 0 — Apartment 1 (0, 0, 11, 15), Apartment 2 (11, 0, 11, 15), Shared entry / stair landing (0, 15, 22, 3); Floor 1 — Apartment 3 (0, 0, 11, 15), Apartment 4 (11, 0, 11, 15), Shared entry / stair landing (0, 15, 22, 3); Floor 2 — Apartment 5 (0, 0, 11, 15), Apartment 6 (11, 0, 11, 15), Shared entry / stair landing (0, 15, 22, 3).
- **OP-051 — Aqueduct Court Apartments** (surface, placed footprint 22×18 m; entry (-716, 1268) to RS-Aurea Street at (-716.371, 1259.299)): Floor 0 — Apartment 1 (11, 0, 11, 15), Apartment 2 (0, 0, 11, 15), Shared entry / stair landing (0, 15, 22, 3); Floor 1 — Apartment 3 (11, 0, 11, 15), Apartment 4 (0, 0, 11, 15), Shared entry / stair landing (0, 15, 22, 3); Floor 2 — Apartment 5 (11, 0, 11, 15), Apartment 6 (0, 0, 11, 15), Shared entry / stair landing (0, 15, 22, 3).
- **OP-052 — Marlin Row House** (surface, placed footprint 10×11 m; entry (-176, -1340.5) to PC-Cross 4 at (-163.696, -1343.231)): Floor 0 — Entry / living (0, 0, 5, 5), Kitchen / flexible room (5, 0, 5, 5), Bedroom (0, 5, 5, 6), Bath (5, 5, 5, 2), Utility / storage (5, 7, 5, 4).
- **OP-053 — Junction Terrace** (surface, placed footprint 11×11 m; entry (1158.5, -51) to VT-Police Row at (1158.5, -40)): Floor 0 — Entry / living (6, 0, 5, 5), Kitchen / flexible room (0, 0, 6, 5), Bedroom (6, 5, 5, 6), Bath (0, 5, 6, 2), Utility / storage (0, 7, 6, 4).
- **OP-054 — Copper Roof House** (surface, placed footprint 12×11 m; entry (1201, -100.5) to VT-Brick Lane at (1191, -100.5)): Floor 0 — Entry / living (0, 0, 6, 5), Kitchen / flexible room (6, 0, 6, 5), Bedroom (0, 5, 6, 6), Bath (6, 5, 6, 2), Utility / storage (6, 7, 6, 4).
- **OP-055 — Casa del Patio** (surface, placed footprint 10×10 m; entry (-1453, -320) to SU-AL-02 at (-1439.259, -320)): Floor 0 — Entry / living (5, 0, 5, 5), Kitchen / flexible room (0, 0, 5, 5), Bedroom (5, 5, 5, 5), Bath (0, 5, 5, 2), Utility / storage (0, 7, 5, 3).
- **OP-056 — Morning Tide Chapel** (surface, placed footprint 22×16 m; entry (1201, -83) to VT-Brick Lane at (1191, -83)): Floor 0 — Gathering hall (0, 0, 22, 11), Entry / vestibule (0, 11, 11, 5), Community / storage (11, 11, 11, 5).
- **OP-057 — Coral Room Casino & Club** (surface, placed footprint 24×34 m; entry (-174, -1281) to PC-Coral Avenue at (-173.812, -1292.781)): Floor 0 — Open gaming / entertainment shell (0, 0, 34, 18), Entry / circulation (17, 18, 17, 6), Service / staff shell (0, 18, 17, 6); Floor 1 — Flexible upper hall (0, 0, 34, 18), Entry / circulation (17, 18, 17, 6), Service / staff shell (0, 18, 17, 6).
- **OP-058 — Moon Bay Beach House** (surface, placed footprint 15×13 m; entry (-212.5, -1497) to ACCESS-OP-058 at (-220, -1494)): Floor 0 — Entry / living (0, 0, 7, 6), Kitchen / flexible room (7, 0, 8, 6), Bedroom (0, 6, 7, 7), Bath (7, 6, 8, 3), Utility / storage (7, 9, 8, 4).
- **OP-059 — Breakwater Cottage** (surface, placed footprint 16×13 m; entry (-72, -1499) to ACCESS-OP-059 at (-80, -1495)): Floor 0 — Entry / living (8, 0, 8, 6), Kitchen / flexible room (0, 0, 8, 6), Bedroom (8, 6, 8, 7), Bath (0, 6, 8, 3), Utility / storage (0, 9, 8, 4).
- **OP-060 — Westwind Beach Lodge** (surface, placed footprint 17×13 m; entry (-1703, -303.5) to ACCESS-OP-060 at (-1701, -300)): Floor 0 — Entry / living (0, 0, 8, 6), Kitchen / flexible room (8, 0, 9, 6), Bedroom (0, 6, 8, 7), Bath (8, 6, 9, 3), Utility / storage (8, 9, 9, 4).
- **OP-061 — Cloudroot Lodge** (surface, placed footprint 12×12 m; entry (-320, 791) to ACCESS-OP-061 at (-325, 800)): Floor 0 — Entry / living (6, 0, 6, 6), Kitchen / flexible room (0, 0, 6, 6), Bedroom (6, 6, 6, 6), Bath (0, 6, 6, 3), Utility / storage (0, 9, 6, 3).
- **OP-062 — Harbor Lower Residence** (underground, placed footprint 8×8 m; entry (469, -1285) to PC-Coral Avenue at (468.766, -1296.945)): Floor 0 — Entry / living (0, 0, 5, 4), Kitchen / flexible room (5, 0, 6, 4), Bedroom (0, 4, 5, 5), Bath (5, 4, 6, 2), Utility / storage (5, 6, 6, 3).
- **OP-063 — Pump Station Annex** (underground, placed footprint 8×8 m; entry (433, -1285) to PC-Coral Avenue at (432.78, -1296.241)): Floor 0 — Entry / living (6, 0, 6, 4), Kitchen / flexible room (0, 0, 6, 4), Bedroom (6, 4, 6, 5), Bath (0, 4, 6, 2), Utility / storage (0, 6, 6, 3).
- **OP-064 — Mill Annex Residence** (underground, placed footprint 8×8 m; entry (1523, -189) to VT-Canopy Avenue at (1534, -189)): Floor 0 — Entry / living (0, 0, 5, 5), Kitchen / flexible room (5, 0, 5, 5), Bedroom (0, 5, 5, 5), Bath (5, 5, 5, 2), Utility / storage (5, 7, 5, 3).
- **OP-065 — Culvert Annex** (underground, placed footprint 8×8 m; entry (1523, -177) to VT-Canopy Avenue at (1534, -177)): Floor 0 — Entry / living (6, 0, 5, 5), Kitchen / flexible room (0, 0, 6, 5), Bedroom (6, 5, 5, 5), Bath (0, 5, 6, 2), Utility / storage (0, 7, 6, 3).
- **OP-066 — Stone Vault Annex** (underground, placed footprint 8×8 m; entry (-403, 1074) to RS-Terrace Drive at (-402.526, 1063.991)): Floor 0 — Entry / living (0, 0, 6, 5), Kitchen / flexible room (6, 0, 6, 5), Bedroom (0, 5, 6, 5), Bath (6, 5, 6, 2), Utility / storage (6, 7, 6, 3).
- **OP-067 — Casa del Aljibe** (underground, placed footprint 8×8 m; entry (-1463, -425) to SU-Meridian Boulevard at (-1463, -410)): Floor 0 — Entry / living (5, 0, 5, 4), Kitchen / flexible room (0, 0, 5, 4), Bedroom (5, 4, 5, 5), Bath (0, 4, 5, 2), Utility / storage (0, 6, 5, 3).
- **OP-068 — Harbor Bonded Store** (underground, placed footprint 8×8 m; entry (531, -1287) to PC-Coral Avenue at (530.782, -1298.158)): Floor 0 — Open storage / customizable hall (0, 0, 28, 19), Receiving / loading (0, 19, 14, 5), Office / utility (14, 19, 14, 5).
- **OP-069 — Cane Mill Lower Depot** (underground, placed footprint 8×8 m; entry (1523, -165) to VT-Canopy Avenue at (1534, -165)): Floor 0 — Open storage / customizable hall (0, 0, 32, 15), Receiving / loading (16, 15, 16, 5), Office / utility (0, 15, 16, 5).
- **OP-070 — Aljibe Storage** (underground, placed footprint 8×8 m; entry (-1475, -425) to SU-Meridian Boulevard at (-1475, -410)): Floor 0 — Open storage / customizable hall (0, 0, 24, 19), Receiving / loading (0, 19, 12, 5), Office / utility (12, 19, 12, 5).

| Unit rent / week | Configured apartment/duplex units |
| --- | --- |
| 50 | 24 |
| 75 | 27 |
| 85 | 3 |
| 100 | 48 |
| 120 | 21 |
| 180 | 64 |
| 220 | 42 |
| 300 | 43 |

<a id="sec-8-6"></a>
### 8.6. Public facilities, commercial services and housing

All four counties retain separate city police and county sheriff police, jail, hospital, bank and post office. Each institution is controlled by the correct authorized organization; never include public properties in the purchasable catalog. The national Government HQ is in Rockstone; the one Military base and one State Prison are in Avista; arrival terminal is in Tropica. Every facility record has a distinct ID, service zone, opening/operating state, actual employer, capacity and authority; share shells only by explicitly separate service IDs. There are 94 urban facility, housing and outdoor venue records plus national campus buildings. Public interiors have authored gross zone dimensions in public_facility_floorplans.json. Functional object categories identify what is to be placed in the finished non-ownable area; positions and permissions derive from the owning GDD systems, not a pre-spawned duplicate inventory. For apartment buildings, use six-unit and twelve-unit template counts; reserve private kitchen/bath/sleep zones within each unit and shared circulation. No extra occupants beyond GDD.

| ID | County / district | Name / address | SW E,N | Plan W×D/floors/units | Required functional zones |
| --- | --- | --- | --- | --- | --- |
| FAC-001 | Tropica / Civic Key | Paradise City Police Department / 100 Palm Court Avenue, Paradise City, Tropica | (277, -1077) | 28×24 / 2 / 0 | Lobby; duty; evidence; staff; administration |
| FAC-002 | Tropica / Civic Key | Tropica County Sheriff's Office / 105 Palm Avenue, Paradise City, Tropica | (331, -1127) | 24×20 / 2 / 0 | Public desk; duty; records; equipment |
| FAC-003 | Tropica / Civic Key | Tropica Detention Center / 110 Palm Avenue, Paradise City, Tropica | (361, -1081) | 30×24 / 2 / 0 | Intake; cells; common space; kitchen; laundry; cleaning; reclaim |
| FAC-004 | Tropica / Civic Key | Tropica Medical Center / 106 Palm Avenue, Paradise City, Tropica | (329, -1081) | 34×28 / 2 / 0 | Reception; treatment; recovery; supplies; EMT duty |
| FAC-005 | Tropica / Civic Key | Tropica Island Trust / 109 Palm Avenue, Paradise City, Tropica | (359, -1125) | 20×18 / 1 / 0 | Public teller hall; staff office |
| FAC-006 | Tropica / Civic Key | Paradise City Post Office / 109 Civic Boulevard, Paradise City, Tropica | (389, -1053) | 16×12 / 1 / 0 | Public payment counter; staff workstation |
| FAC-007 | Tropica / Coral Mile | Palm Corner Market / 108 Ocean Drive, Paradise City, Tropica | (-110, -1345) | 14×12 / 1 / 0 | Sales floor; checkout; stock |
| FAC-008 | Tropica / Coral Mile | Coral Market / 103 Coral Avenue, Paradise City, Tropica | (-230, -1331) | 24×20 / 1 / 0 | Sales; checkout; stock; management |
| FAC-009 | Tropica / Coral Mile | Ocean Drive Cafe / 100 Paradise Boulevard, Paradise City, Tropica | (-210, -1203) | 20×16 / 1 / 0 | Ordering; kitchen; seating; stock |
| FAC-010 | Tropica / Coral Mile | Palmhaven Barber & Salon / 100 Ocean Drive, Paradise City, Tropica | (-220, -1347) | 12×10 / 1 / 0 | Reception; service; supplies |
| FAC-011 | Tropica / Coral Mile | Coral Coast Clothiers / 102 Ocean Drive, Paradise City, Tropica | (-206, -1347) | 16×12 / 1 / 0 | Retail; fitting; stock |
| FAC-012 | Tropica / Coral Mile | Island Tobacco / 101 Coral Avenue, Paradise City, Tropica | (-244, -1319) | 12×10 / 1 / 0 | Sales; stock |
| FAC-013 | Tropica / Palmhaven | Palmhaven Apartments / 104 Plumeria Street, Paradise City, Tropica | (-306, -1075) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-014 | Tropica / Palmhaven | Palmhaven Court Apartments / 107 Plumeria Street, Paradise City, Tropica | (-264, -1075) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-015 | Tropica / Coral Mile | Coral Mile Apartments / 117 Coral Avenue, Paradise City, Tropica | (-86, -1329) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-016 | Tropica / Coral Mile | Coral Mile Court Apartments / 118 Coral Avenue, Paradise City, Tropica | (-74, -1279) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-017 | Tropica / Tideworks | Tideworks Apartments / 127 Coral Avenue, Paradise City, Tropica | (489, -1331) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-018 | Tropica / Civic Key | Civic Key Apartments / 112 Palm Avenue, Paradise City, Tropica | (389, -1081) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-019 | Tropica / Civic Key | Civic Key Court Apartments / 106 Civic Boulevard, Paradise City, Tropica | (331, -1015) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-020 | Palmera / Charter Square | Ventura Police Department / 130 Station Street, Ventura, Palmera | (1597, -31) | 28×24 / 2 / 0 | Lobby; duty; evidence; staff; administration |
| FAC-021 | Palmera / Charter Square | Palmera County Sheriff's Office / 129 Station Street, Ventura, Palmera | (1595, -75) | 24×20 / 2 / 0 | Public desk; duty; records; equipment |
| FAC-022 | Palmera / Charter Square | Palmera Detention Center / 125 Station Street, Ventura, Palmera | (1561, -75) | 30×24 / 2 / 0 | Intake; cells; common space; kitchen; laundry; cleaning; reclaim |
| FAC-023 | Palmera / Charter Square | Palmera Medical Center / 126 Station Street, Ventura, Palmera | (1559, -31) | 34×28 / 2 / 0 | Reception; treatment; recovery; supplies; EMT duty |
| FAC-024 | Palmera / Charter Square | Palmera Island Trust / 109 Canopy Avenue, Ventura, Palmera | (1545, -97) | 20×18 / 1 / 0 | Public teller hall; staff office |
| FAC-025 | Palmera / Charter Square | Ventura Post Office / 123 Station Street, Ventura, Palmera | (1545, -67) | 16×12 / 1 / 0 | Public payment counter; staff workstation |
| FAC-026 | Palmera / Junction Heights | Station Corner Store / 112 Brick Lane, Ventura, Palmera | (1169, -7) | 14×12 / 1 / 0 | Sales floor; checkout; stock |
| FAC-027 | Palmera / Junction Heights | Foundry Grocery / 107 Station Street, Ventura, Palmera | (1213, -71) | 24×20 / 1 / 0 | Sales; checkout; stock; management |
| FAC-028 | Palmera / Junction Heights | Depot Diner / 114 Station Street, Ventura, Palmera | (1267, -31) | 20×16 / 1 / 0 | Ordering; kitchen; seating; stock |
| FAC-029 | Palmera / Junction Heights | Ventura Barber Shop / 121 Station Street, Ventura, Palmera | (1289, -63) | 12×10 / 1 / 0 | Reception; service; supplies |
| FAC-030 | Palmera / Junction Heights | Market Street Apparel / 108 Brick Lane, Ventura, Palmera | (1169, -67) | 16×12 / 1 / 0 | Retail; fitting; stock |
| FAC-031 | Palmera / Junction Heights | Brick Lane Tobacco / 116 Brick Lane, Ventura, Palmera | (1169, 11) | 12×10 / 1 / 0 | Sales; stock |
| FAC-032 | Palmera / Canopy Park | Canopy Park Apartments / 109 Garden Street, Ventura, Palmera | (1367, 119) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-033 | Palmera / Canopy Park | Canopy Park Court Apartments / 110 Garden Street, Ventura, Palmera | (1367, 159) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-034 | Palmera / Junction Heights | Junction Heights Apartments / 110 Station Street, Ventura, Palmera | (1243, -31) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-035 | Palmera / Junction Heights | Junction Heights Court Apartments / 113 Station Street, Ventura, Palmera | (1241, -71) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-036 | Palmera / Foundry Belt | Foundry Belt Apartments / 105 Charter Avenue, Ventura, Palmera | (1433, -189) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-037 | Palmera / Charter Square | Charter Square Apartments / 111 Canopy Avenue, Ventura, Palmera | (1545, 1) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-038 | Puerto / Forum Hill | Rockstone Police Department / 102 Crown Boulevard, Rockstone, Puerto | (-421, 1170) | 28×24 / 2 / 0 | Lobby; duty; evidence; staff; administration |
| FAC-039 | Puerto / Forum Hill | Puerto County Sheriff's Office / 101 Capitol Terrace, Rockstone, Puerto | (-459, 1328) | 24×20 / 2 / 0 | Public desk; duty; records; equipment |
| FAC-040 | Puerto / Forum Hill | Puerto Detention Center / 105 Capitol Terrace, Rockstone, Puerto | (-335, 1324) | 30×24 / 2 / 0 | Intake; cells; common space; kitchen; laundry; cleaning; reclaim |
| FAC-041 | Puerto / Forum Hill | Puerto Medical Center / 104 Crown Boulevard, Rockstone, Puerto | (-367, 1170) | 34×28 / 2 / 0 | Reception; treatment; recovery; supplies; EMT duty |
| FAC-042 | Puerto / Forum Hill | Puerto Island Trust / 106 Crown Boulevard, Rockstone, Puerto | (-335, 1170) | 20×18 / 1 / 0 | Public teller hall; staff office |
| FAC-043 | Puerto / Forum Hill | Rockstone Post Office / 100 Forum Avenue, Rockstone, Puerto | (-417, 1282) | 16×12 / 1 / 0 | Public payment counter; staff workstation |
| FAC-044 | Puerto / Piazza Aurea | Magnolia Corner Market / 100 Aurea Street, Rockstone, Puerto | (-763, 1270) | 14×12 / 1 / 0 | Sales floor; checkout; stock |
| FAC-045 | Puerto / Piazza Aurea | Aurea Market / 111 Via Aurea, Rockstone, Puerto | (-685, 1302) | 24×20 / 1 / 0 | Sales; checkout; stock; management |
| FAC-046 | Puerto / Piazza Aurea | Forum Cafe / 103 Aurea Street, Rockstone, Puerto | (-755, 1230) | 20×16 / 1 / 0 | Ordering; kitchen; seating; stock |
| FAC-047 | Puerto / Piazza Aurea | Laurel Barber & Salon / 103 Via Aurea, Rockstone, Puerto | (-685, 1200) | 12×10 / 1 / 0 | Reception; service; supplies |
| FAC-048 | Puerto / Piazza Aurea | Via Aurea Clothiers / 115 Via Aurea, Rockstone, Puerto | (-685, 1326) | 16×12 / 1 / 0 | Retail; fitting; stock |
| FAC-049 | Puerto / Piazza Aurea | Crown Tobacco / 100 Via Aurea, Rockstone, Puerto | (-715, 1192) | 12×10 / 1 / 0 | Sales; stock |
| FAC-050 | Puerto / Olive Steps | Olive Steps Apartments / 102 Terrace Drive, Rockstone, Puerto | (-705, 1084) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-051 | Puerto / Piazza Aurea | Piazza Aurea Apartments / 112 Via Aurea, Rockstone, Puerto | (-723, 1314) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-052 | Puerto / Kilnside | Kilnside Apartments / 109 Terrace Drive, Rockstone, Puerto | (-415, 1032) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-053 | Puerto / Forum Hill | Forum Hill Apartments / 100 Crown Boulevard, Rockstone, Puerto | (-445, 1170) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-054 | Avista / Meridian Center | Suerte Police Department / 103 Paseo de la Fuente, Suerte, Avista | (-1371, -343) | 28×24 / 2 / 0 | Lobby; duty; evidence; staff; administration |
| FAC-055 | Avista / Meridian Center | Avista County Sheriff's Office / 101 Paseo de la Fuente, Suerte, Avista | (-1367, -397) | 24×20 / 2 / 0 | Public desk; duty; records; equipment |
| FAC-056 | Avista / Meridian Center | Avista Detention Center / 108 Avenida Meridiana, Suerte, Avista | (-1321, -397) | 30×24 / 2 / 0 | Intake; cells; common space; kitchen; laundry; cleaning; reclaim |
| FAC-057 | Avista / Meridian Center | Avista Medical Center / 101 Calle Palma, Suerte, Avista | (-1323, -349) | 34×28 / 2 / 0 | Reception; treatment; recovery; supplies; EMT duty |
| FAC-058 | Avista / Meridian Center | Avista Island Trust / 101 Calle Olivo, Suerte, Avista | (-1257, -397) | 20×18 / 1 / 0 | Public teller hall; staff office |
| FAC-059 | Avista / Meridian Center | Suerte Post Office / 104 Calle Olivo, Suerte, Avista | (-1291, -331) | 16×12 / 1 / 0 | Public payment counter; staff workstation |
| FAC-060 | Avista / Mirage Row | Mercado La Esquina / 112 Calle Luna, Suerte, Avista | (-1529, -195) | 14×12 / 1 / 0 | Sales floor; checkout; stock |
| FAC-061 | Avista / Mirage Row | Mercado del Sol / 100 Avenida del Ocaso, Suerte, Avista | (-1461, -287) | 24×20 / 1 / 0 | Sales; checkout; stock; management |
| FAC-062 | Avista / Mirage Row | Cafe de la Mesa / 102 Paseo de las Luces, Suerte, Avista | (-1457, -223) | 20×16 / 1 / 0 | Ordering; kitchen; seating; stock |
| FAC-063 | Avista / Mirage Row | Barbería Palma / 105 Avenida de la Mesa, Suerte, Avista | (-1475, -195) | 12×10 / 1 / 0 | Reception; service; supplies |
| FAC-064 | Avista / Mirage Row | Ropa del Sol / 100 Paseo de las Luces, Suerte, Avista | (-1567, -223) | 16×12 / 1 / 0 | Retail; fitting; stock |
| FAC-065 | Avista / Mirage Row | Tabacos Olivo / 101 Avenida de la Mesa, Suerte, Avista | (-1557, -195) | 12×10 / 1 / 0 | Sales; stock |
| FAC-066 | Avista / Mesa Gardens | Mesa Gardens Apartments / 107 Avenida de la Mesa, Suerte, Avista | (-1319, -207) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-067 | Avista / Mirage Row | Mirage Row Apartments / 100 Calle Luna, Suerte, Avista | (-1539, -335) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-068 | Avista / Cinder Flats | Cinder Flats Apartments / 105 Avenida Meridiana, Suerte, Avista | (-1455, -449) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-069 | Avista / Meridian Center | Meridian Center Apartments / 103 Calle Olivo, Suerte, Avista | (-1257, -339) | 24×20 / 3 / 12 | 12 units; shared stair; entry; private storage |
| FAC-070 | Tropica / Coral Mile | Coral Coast Jewelers / 105 Seagrape Lane, Paradise City, Tropica | (-126, -1201) | 18×14 / 1 / 0 | Sales; display; stock |
| FAC-071 | Tropica / Coral Mile | Coral Ink Studio / 110 Ocean Drive, Paradise City, Tropica | (-92, -1345) | 12×10 / 1 / 0 | Reception; service; supplies |
| FAC-072 | Tropica / Coral Mile | Coral General & Electronics / 100 Coral Beachwalk, Paradise City, Tropica | (-158, -1387) | 18×14 / 1 / 0 | Sales; electronics; stock |
| FAC-073 | Tropica / Tideworks | Paradiso Arrival Terminal / 100 Marina Avenue, Paradise City, Tropica | (417, -1267) | 28×24 / 1 / 0 | Arrival square; roster intake; delivery receipt |
| FAC-074 | Tropica / Palmhaven | Twin Palms Duplex / 100 Plumeria Street, Paradise City, Tropica | (-302, -1119) | 16×12 / 1 / 2 | Two independent units |
| FAC-075 | Palmera / Junction Heights | Ventura Pawn & Loan / 119 Brick Lane, Ventura, Palmera | (1201, 19) | 16×12 / 1 / 0 | Appraisal; sales; stock |
| FAC-076 | Palmera / Foundry Belt | Foundry Outfitters / 100 Canopy Avenue, Ventura, Palmera | (1505, -211) | 18×14 / 1 / 0 | Sales; defined equipment service; storage |
| FAC-077 | Palmera / Foundry Belt | Palmera Workers Hall / 108 Charter Avenue, Ventura, Palmera | (1387, -163) | 24×18 / 1 / 0 | Notice board; meeting; office; social |
| FAC-078 | Palmera / Junction Heights | The Lantern Society / 104 Station Street, Ventura, Palmera | (1165, -31) | 20×16 / 1 / 0 | Social hall; private meeting; office |
| FAC-079 | Palmera / Junction Heights | Station Street Billiards / 117 Station Street, Ventura, Palmera | (1269, -71) | 20×16 / 1 / 0 | Pool; darts; seating; equipment |
| FAC-080 | Palmera / Foundry Belt | Foundry Athletic Club / 102 Charter Avenue, Ventura, Palmera | (1379, -217) | 32×26 / 1 / 0 | Ring; cage; gym; equipment; spectators |
| FAC-081 | Puerto / Forum Hill | Paradiso Government House / 103 Capitol Terrace, Rockstone, Puerto | (-367, 1318) | 36×28 / 1 / 0 | Public records; treasury; executive office; meeting |
| FAC-082 | Puerto / Kilnside | Crown Ridge Outfitters / 100 Kiln Road, Rockstone, Puerto | (-333, 1076) | 16×12 / 1 / 0 | Permit; gear; submission |
| FAC-083 | Avista / Mirage Row | Gran Hotel del Sol & Casino / 104 Calle Luna, Suerte, Avista | (-1557, -287) | 42×36 / 1 / 0 | Gaming hall; cashier; staff; funded storage; seating |
| FAC-084 | Avista / Mirage Row | Bolera del Sol / 108 Calle Luna, Suerte, Avista | (-1551, -223) | 36×24 / 1 / 0 | Lanes; seating; equipment |
| FAC-085 | Avista / Mirage Row | Posada del Sol / 103 Calle Luna, Suerte, Avista | (-1493, -331) | 26×16 / 1 / 6 | Six rooms; reception; service |
| FAC-086 | Avista / Cinder Flats | Almacenes del Cobre / 100 Pasaje del Mercado, Suerte, Avista | (-1369, -455) | 30×22 / 1 / 0 | Receiving; storage; dispatch |
| FAC-087 | Palmera / Canopy Park | Rainbell Apartments / 114 Garden Street, Ventura, Palmera | (1395, 159) | 22×18 / 3 / 6 | Six apartments; shared entry |
| FAC-088 | Tropica / Palmhaven | Palmhaven Half Court / 102 Palm Avenue, Paradise City, Tropica | (-240, -1081) | 18×16 / 1 / 0 | Open-air activity and access |
| FAC-089 | Tropica / Coral Mile | Coral Racquet Court / 106 Ocean Drive, Paradise City, Tropica | (-134, -1345) | 20×36 / 1 / 0 | Open-air activity and access |
| FAC-090 | Avista / Mirage Row | Jardines del Sol Mini Golf / 107 Calle Luna, Suerte, Avista | (-1493, -287) | 36×28 / 1 / 0 | Open-air activity and access |
| FAC-091 | Tropica / Palmhaven | Trade Wind Commons / 100 Palm Avenue, Paradise City, Tropica | (-330, -1081) | 24×20 / 1 / 0 | Open-air activity and access |
| FAC-092 | Palmera / Canopy Park | Canopy Green / 105 Garden Street, Ventura, Palmera | (1343, 115) | 24×20 / 1 / 0 | Open-air activity and access |
| FAC-093 | Puerto / Olive Steps | Crown Garden Square / 101 Magnolia Lane, Rockstone, Puerto | (-747, 1080) | 24×20 / 1 / 0 | Open-air activity and access |
| FAC-094 | Avista / Mesa Gardens | Mesa Shade Park / 102 Calle Palma, Suerte, Avista | (-1365, -205) | 22×18 / 1 / 0 | Open-air activity and access |

**Public room-zone inventory.** Local room rectangles use same convention as §8.5. Outdoor venues use the designated footprint rather than rooms.

- **FAC-001 — Paradise City Police Department**: Floor 0 — Lobby (0, 0, 14, 11), administration (14, 0, 14, 11), evidence (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2); Floor 1 — duty (0, 0, 28, 11), staff (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2).
- **FAC-002 — Tropica County Sheriff's Office**: Floor 0 — Public desk (0, 0, 24, 9), records (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2); Floor 1 — duty (0, 0, 24, 9), equipment (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-003 — Tropica Detention Center**: Floor 0 — Intake (0, 0, 15, 11), laundry (15, 0, 15, 11), common space (0, 13, 15, 11), reclaim (15, 13, 15, 11), Shared circulation / stairs where applicable (0, 11, 30, 2); Floor 1 — cells (0, 0, 15, 11), cleaning (15, 0, 15, 11), kitchen (0, 13, 30, 11), Shared circulation / stairs where applicable (0, 11, 30, 2).
- **FAC-004 — Tropica Medical Center**: Floor 0 — Reception (0, 0, 17, 13), EMT duty (17, 0, 17, 13), recovery (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2); Floor 1 — treatment (0, 0, 34, 13), supplies (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2).
- **FAC-005 — Tropica Island Trust**: Floor 0 — Public teller hall (0, 0, 20, 8), staff office (0, 10, 20, 8), Shared circulation / stairs where applicable (0, 8, 20, 2).
- **FAC-006 — Paradise City Post Office**: Floor 0 — Public payment counter (0, 0, 16, 5), staff workstation (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-007 — Palm Corner Market**: Floor 0 — Sales floor (0, 0, 7, 5), stock (7, 0, 7, 5), checkout (0, 7, 14, 5), Shared circulation / stairs where applicable (0, 5, 14, 2).
- **FAC-008 — Coral Market**: Floor 0 — Sales (0, 0, 12, 9), stock (12, 0, 12, 9), checkout (0, 11, 12, 9), management (12, 11, 12, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-009 — Ocean Drive Cafe**: Floor 0 — Ordering (0, 0, 10, 7), seating (10, 0, 10, 7), kitchen (0, 9, 10, 7), stock (10, 9, 10, 7), Shared circulation / stairs where applicable (0, 7, 20, 2).
- **FAC-010 — Palmhaven Barber & Salon**: Floor 0 — Reception (0, 0, 6, 4), supplies (6, 0, 6, 4), service (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-011 — Coral Coast Clothiers**: Floor 0 — Retail (0, 0, 8, 5), stock (8, 0, 8, 5), fitting (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-012 — Island Tobacco**: Floor 0 — Sales (0, 0, 12, 4), stock (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-013 — Palmhaven Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-014 — Palmhaven Court Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-015 — Coral Mile Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-016 — Coral Mile Court Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-017 — Tideworks Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-018 — Civic Key Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-019 — Civic Key Court Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-020 — Ventura Police Department**: Floor 0 — Lobby (0, 0, 14, 11), administration (14, 0, 14, 11), evidence (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2); Floor 1 — duty (0, 0, 28, 11), staff (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2).
- **FAC-021 — Palmera County Sheriff's Office**: Floor 0 — Public desk (0, 0, 24, 9), records (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2); Floor 1 — duty (0, 0, 24, 9), equipment (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-022 — Palmera Detention Center**: Floor 0 — Intake (0, 0, 15, 11), laundry (15, 0, 15, 11), common space (0, 13, 15, 11), reclaim (15, 13, 15, 11), Shared circulation / stairs where applicable (0, 11, 30, 2); Floor 1 — cells (0, 0, 15, 11), cleaning (15, 0, 15, 11), kitchen (0, 13, 30, 11), Shared circulation / stairs where applicable (0, 11, 30, 2).
- **FAC-023 — Palmera Medical Center**: Floor 0 — Reception (0, 0, 17, 13), EMT duty (17, 0, 17, 13), recovery (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2); Floor 1 — treatment (0, 0, 34, 13), supplies (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2).
- **FAC-024 — Palmera Island Trust**: Floor 0 — Public teller hall (0, 0, 20, 8), staff office (0, 10, 20, 8), Shared circulation / stairs where applicable (0, 8, 20, 2).
- **FAC-025 — Ventura Post Office**: Floor 0 — Public payment counter (0, 0, 16, 5), staff workstation (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-026 — Station Corner Store**: Floor 0 — Sales floor (0, 0, 7, 5), stock (7, 0, 7, 5), checkout (0, 7, 14, 5), Shared circulation / stairs where applicable (0, 5, 14, 2).
- **FAC-027 — Foundry Grocery**: Floor 0 — Sales (0, 0, 12, 9), stock (12, 0, 12, 9), checkout (0, 11, 12, 9), management (12, 11, 12, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-028 — Depot Diner**: Floor 0 — Ordering (0, 0, 10, 7), seating (10, 0, 10, 7), kitchen (0, 9, 10, 7), stock (10, 9, 10, 7), Shared circulation / stairs where applicable (0, 7, 20, 2).
- **FAC-029 — Ventura Barber Shop**: Floor 0 — Reception (0, 0, 6, 4), supplies (6, 0, 6, 4), service (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-030 — Market Street Apparel**: Floor 0 — Retail (0, 0, 8, 5), stock (8, 0, 8, 5), fitting (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-031 — Brick Lane Tobacco**: Floor 0 — Sales (0, 0, 12, 4), stock (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-032 — Canopy Park Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-033 — Canopy Park Court Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-034 — Junction Heights Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-035 — Junction Heights Court Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-036 — Foundry Belt Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-037 — Charter Square Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-038 — Rockstone Police Department**: Floor 0 — Lobby (0, 0, 14, 11), administration (14, 0, 14, 11), evidence (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2); Floor 1 — duty (0, 0, 28, 11), staff (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2).
- **FAC-039 — Puerto County Sheriff's Office**: Floor 0 — Public desk (0, 0, 24, 9), records (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2); Floor 1 — duty (0, 0, 24, 9), equipment (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-040 — Puerto Detention Center**: Floor 0 — Intake (0, 0, 15, 11), laundry (15, 0, 15, 11), common space (0, 13, 15, 11), reclaim (15, 13, 15, 11), Shared circulation / stairs where applicable (0, 11, 30, 2); Floor 1 — cells (0, 0, 15, 11), cleaning (15, 0, 15, 11), kitchen (0, 13, 30, 11), Shared circulation / stairs where applicable (0, 11, 30, 2).
- **FAC-041 — Puerto Medical Center**: Floor 0 — Reception (0, 0, 17, 13), EMT duty (17, 0, 17, 13), recovery (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2); Floor 1 — treatment (0, 0, 34, 13), supplies (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2).
- **FAC-042 — Puerto Island Trust**: Floor 0 — Public teller hall (0, 0, 20, 8), staff office (0, 10, 20, 8), Shared circulation / stairs where applicable (0, 8, 20, 2).
- **FAC-043 — Rockstone Post Office**: Floor 0 — Public payment counter (0, 0, 16, 5), staff workstation (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-044 — Magnolia Corner Market**: Floor 0 — Sales floor (0, 0, 7, 5), stock (7, 0, 7, 5), checkout (0, 7, 14, 5), Shared circulation / stairs where applicable (0, 5, 14, 2).
- **FAC-045 — Aurea Market**: Floor 0 — Sales (0, 0, 12, 9), stock (12, 0, 12, 9), checkout (0, 11, 12, 9), management (12, 11, 12, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-046 — Forum Cafe**: Floor 0 — Ordering (0, 0, 10, 7), seating (10, 0, 10, 7), kitchen (0, 9, 10, 7), stock (10, 9, 10, 7), Shared circulation / stairs where applicable (0, 7, 20, 2).
- **FAC-047 — Laurel Barber & Salon**: Floor 0 — Reception (0, 0, 6, 4), supplies (6, 0, 6, 4), service (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-048 — Via Aurea Clothiers**: Floor 0 — Retail (0, 0, 8, 5), stock (8, 0, 8, 5), fitting (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-049 — Crown Tobacco**: Floor 0 — Sales (0, 0, 12, 4), stock (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-050 — Olive Steps Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-051 — Piazza Aurea Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-052 — Kilnside Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-053 — Forum Hill Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-054 — Suerte Police Department**: Floor 0 — Lobby (0, 0, 14, 11), administration (14, 0, 14, 11), evidence (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2); Floor 1 — duty (0, 0, 28, 11), staff (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2).
- **FAC-055 — Avista County Sheriff's Office**: Floor 0 — Public desk (0, 0, 24, 9), records (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2); Floor 1 — duty (0, 0, 24, 9), equipment (0, 11, 24, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-056 — Avista Detention Center**: Floor 0 — Intake (0, 0, 15, 11), laundry (15, 0, 15, 11), common space (0, 13, 15, 11), reclaim (15, 13, 15, 11), Shared circulation / stairs where applicable (0, 11, 30, 2); Floor 1 — cells (0, 0, 15, 11), cleaning (15, 0, 15, 11), kitchen (0, 13, 30, 11), Shared circulation / stairs where applicable (0, 11, 30, 2).
- **FAC-057 — Avista Medical Center**: Floor 0 — Reception (0, 0, 17, 13), EMT duty (17, 0, 17, 13), recovery (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2); Floor 1 — treatment (0, 0, 34, 13), supplies (0, 15, 34, 13), Shared circulation / stairs where applicable (0, 13, 34, 2).
- **FAC-058 — Avista Island Trust**: Floor 0 — Public teller hall (0, 0, 20, 8), staff office (0, 10, 20, 8), Shared circulation / stairs where applicable (0, 8, 20, 2).
- **FAC-059 — Suerte Post Office**: Floor 0 — Public payment counter (0, 0, 16, 5), staff workstation (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-060 — Mercado La Esquina**: Floor 0 — Sales floor (0, 0, 7, 5), stock (7, 0, 7, 5), checkout (0, 7, 14, 5), Shared circulation / stairs where applicable (0, 5, 14, 2).
- **FAC-061 — Mercado del Sol**: Floor 0 — Sales (0, 0, 12, 9), stock (12, 0, 12, 9), checkout (0, 11, 12, 9), management (12, 11, 12, 9), Shared circulation / stairs where applicable (0, 9, 24, 2).
- **FAC-062 — Cafe de la Mesa**: Floor 0 — Ordering (0, 0, 10, 7), seating (10, 0, 10, 7), kitchen (0, 9, 10, 7), stock (10, 9, 10, 7), Shared circulation / stairs where applicable (0, 7, 20, 2).
- **FAC-063 — Barbería Palma**: Floor 0 — Reception (0, 0, 6, 4), supplies (6, 0, 6, 4), service (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-064 — Ropa del Sol**: Floor 0 — Retail (0, 0, 8, 5), stock (8, 0, 8, 5), fitting (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-065 — Tabacos Olivo**: Floor 0 — Sales (0, 0, 12, 4), stock (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-066 — Mesa Gardens Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-067 — Mirage Row Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-068 — Cinder Flats Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-069 — Meridian Center Apartments**: Floor 0 — Unit 1 (0, 0, 6, 17), Unit 2 (6, 0, 6, 17), Unit 3 (12, 0, 6, 17), Unit 4 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 1 — Unit 5 (0, 0, 6, 17), Unit 6 (6, 0, 6, 17), Unit 7 (12, 0, 6, 17), Unit 8 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3); Floor 2 — Unit 9 (0, 0, 6, 17), Unit 10 (6, 0, 6, 17), Unit 11 (12, 0, 6, 17), Unit 12 (18, 0, 6, 17), Shared corridor / stairs (0, 17, 24, 3).
- **FAC-070 — Coral Coast Jewelers**: Floor 0 — Sales (0, 0, 9, 6), stock (9, 0, 9, 6), display (0, 8, 18, 6), Shared circulation / stairs where applicable (0, 6, 18, 2).
- **FAC-071 — Coral Ink Studio**: Floor 0 — Reception (0, 0, 6, 4), supplies (6, 0, 6, 4), service (0, 6, 12, 4), Shared circulation / stairs where applicable (0, 4, 12, 2).
- **FAC-072 — Coral General & Electronics**: Floor 0 — Sales (0, 0, 9, 6), stock (9, 0, 9, 6), electronics (0, 8, 18, 6), Shared circulation / stairs where applicable (0, 6, 18, 2).
- **FAC-073 — Paradiso Arrival Terminal**: Floor 0 — Arrival square (0, 0, 14, 11), delivery receipt (14, 0, 14, 11), roster intake (0, 13, 28, 11), Shared circulation / stairs where applicable (0, 11, 28, 2).
- **FAC-074 — Twin Palms Duplex**: Floor 0 — Unit 1 (0, 0, 8, 12), Unit 2 (8, 0, 8, 12).
- **FAC-075 — Ventura Pawn & Loan**: Floor 0 — Appraisal (0, 0, 8, 5), stock (8, 0, 8, 5), sales (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-076 — Foundry Outfitters**: Floor 0 — Sales (0, 0, 9, 6), storage (9, 0, 9, 6), defined equipment service (0, 8, 18, 6), Shared circulation / stairs where applicable (0, 6, 18, 2).
- **FAC-077 — Palmera Workers Hall**: Floor 0 — Notice board (0, 0, 12, 8), office (12, 0, 12, 8), meeting (0, 10, 12, 8), social (12, 10, 12, 8), Shared circulation / stairs where applicable (0, 8, 24, 2).
- **FAC-078 — The Lantern Society**: Floor 0 — Social hall (0, 0, 10, 7), office (10, 0, 10, 7), private meeting (0, 9, 20, 7), Shared circulation / stairs where applicable (0, 7, 20, 2).
- **FAC-079 — Station Street Billiards**: Floor 0 — Pool (0, 0, 10, 7), seating (10, 0, 10, 7), darts (0, 9, 10, 7), equipment (10, 9, 10, 7), Shared circulation / stairs where applicable (0, 7, 20, 2).
- **FAC-080 — Foundry Athletic Club**: Floor 0 — Ring (0, 0, 10, 12), gym (10, 0, 11, 12), spectators (21, 0, 11, 12), cage (0, 14, 16, 12), equipment (16, 14, 16, 12), Shared circulation / stairs where applicable (0, 12, 32, 2).
- **FAC-081 — Paradiso Government House**: Floor 0 — Public records (0, 0, 18, 13), executive office (18, 0, 18, 13), treasury (0, 15, 18, 13), meeting (18, 15, 18, 13), Shared circulation / stairs where applicable (0, 13, 36, 2).
- **FAC-082 — Crown Ridge Outfitters**: Floor 0 — Permit (0, 0, 8, 5), submission (8, 0, 8, 5), gear (0, 7, 16, 5), Shared circulation / stairs where applicable (0, 5, 16, 2).
- **FAC-083 — Gran Hotel del Sol & Casino**: Floor 0 — Gaming hall (0, 0, 14, 17), staff (14, 0, 14, 17), seating (28, 0, 14, 17), cashier (0, 19, 21, 17), funded storage (21, 19, 21, 17), Shared circulation / stairs where applicable (0, 17, 42, 2).
- **FAC-084 — Bolera del Sol**: Floor 0 — Lanes (0, 0, 18, 11), equipment (18, 0, 18, 11), seating (0, 13, 36, 11), Shared circulation / stairs where applicable (0, 11, 36, 2).
- **FAC-085 — Posada del Sol**: Floor 0 — Guest unit 1 (0, 0, 4, 12), Guest unit 2 (4, 0, 4, 12), Guest unit 3 (8, 0, 5, 12), Guest unit 4 (13, 0, 4, 12), Guest unit 5 (17, 0, 4, 12), Guest unit 6 (21, 0, 5, 12), External covered guest walk / reception edge (0, 12, 26, 4).
- **FAC-086 — Almacenes del Cobre**: Floor 0 — Receiving (0, 0, 15, 10), dispatch (15, 0, 15, 10), storage (0, 12, 30, 10), Shared circulation / stairs where applicable (0, 10, 30, 2).
- **FAC-087 — Rainbell Apartments**: Floor 0 — Unit 1 (0, 0, 11, 15), Unit 2 (11, 0, 11, 15), Shared corridor / stairs (0, 15, 22, 3); Floor 1 — Unit 3 (0, 0, 11, 15), Unit 4 (11, 0, 11, 15), Shared corridor / stairs (0, 15, 22, 3); Floor 2 — Unit 5 (0, 0, 11, 15), Unit 6 (11, 0, 11, 15), Shared corridor / stairs (0, 15, 22, 3).
- **FAC-088 — Palmhaven Half Court**: outdoor 18×16 m; Open-air activity and access.
- **FAC-089 — Coral Racquet Court**: outdoor 20×36 m; Open-air activity and access.
- **FAC-090 — Jardines del Sol Mini Golf**: outdoor 36×28 m; Open-air activity and access.
- **FAC-091 — Trade Wind Commons**: outdoor 24×20 m; Open-air activity and access.
- **FAC-092 — Canopy Green**: outdoor 24×20 m; Open-air activity and access.
- **FAC-093 — Crown Garden Square**: outdoor 24×20 m; Open-air activity and access.
- **FAC-094 — Mesa Shade Park**: outdoor 22×18 m; Open-air activity and access.

<a id="sec-8-7"></a>
### 8.7. National institutional campuses

Both campuses are fictional playable institutional sites in Avista County. Their precise exterior reservations, individual buildings, grounds, local pedestrian spines and floor zone layouts are in the campus register. They are original low-rise tropical institutions. No real-world security systems, facility vulnerability, operational access method, restricted equipment configuration or escape route is modeled from a real institution; use only designed fictional interactions and existing authoritative access policies. All permission/custody/command validation remains in Sections 4 and 6.

**Fort Paradiso, MIL.** Campus southwest (-1120,220), northeast (-620,720), 250,000 m². Fort Ridge Road joins Route 1 to the campus walkway. Ten buildings provide service administration/enlistment, command and duty, two barracks with 25 bed spaces each, mess, fitness/training, equipment issue/repair, supply depot, welfare/medical, facilities workshop and emergency-assistance training. Five outdoor zones provide assembly, physical training, supervised emergency exercises, shaded commons and supply staging. The 50 physical bed spaces do not change the 50 authorized Military posts (32/10/5/2/1) or the 500 resident cap; temporary bed allocation is not residence reassignment. Service and supply tasks use real funded commitments. No playable vehicle dependency; access by pedestrian campus paths and permitted entry links.

**Paradiso State Prison, PRISON.** Southwest (-1100,-250), northeast (-850,150), 100,000 m². West Ridge Road joins Route 1 to the fictional campus walkway. Eight low-rise buildings provide reception, booking/discharge/reclaim, two 24-bed housing buildings, healthcare, funded meals, laundry/custodial work, education/indoor recreation and facilities support. 48 physical sleeping spaces are initial capacity reservations, not guaranteed inmate or guard populations; configure admission/overflow handling with existing lawful custody rules, and never create phantom beds or silently discharge to resolve capacity. Housing rooms include shared sanitation, common/social space, resting and quiet rooms; healthcare and private areas protect privacy. Durable light concrete/masonry, corrosion-resistant finishes, tropical vegetation buffers, covered walks, drainage, ample natural light in public/community areas and weather-protected recreation give the institution a coherent climate-adapted identity. Institutional kitchen runs Tray Rush; laundry runs Spin Cycle; indoor and outdoor Clean Sweep zones remain separate. The active-care and prison-sleep contract in §4.19.4 is unchanged. Escape is a stateful authored fictional event with failure outcome, not a real security bypass or a guaranteed physical exploit. All authorized movement, work, bookings and reclaim obey custody state. Staff and resident capacity, staffing, food and funding must validate against the common 500-person economy.

| Campus building | Name | SW (E,N) | W×D / floors | Beds | Function |
| --- | --- | --- | --- | --- | --- |
| MIL-01 | Service and Administration Hall | (-1096, 600) | 60×36 / 2 | 0 | Enlistment, administration, duty and command |
| MIL-02 | Barracks 1 | (-1096, 490) | 64×42 / 1 | 25 | Assigned temporary accommodation and private equipment storage |
| MIL-03 | Barracks 2 | (-1008, 490) | 64×42 / 1 | 25 | Assigned temporary accommodation and private equipment storage |
| MIL-04 | Mess and Commons | (-920, 498) | 62×34 / 1 | 0 | Funded food service and off-duty social activity |
| MIL-05 | Training and Fitness Hall | (-820, 490) | 72×44 / 1 | 0 | Supervised training and qualification anchors |
| MIL-06 | Equipment Issue and Maintenance | (-1090, 360) | 58×40 / 1 | 0 | Canonical equipment issue, return, inspection and funded repair |
| MIL-07 | Supply Depot | (-1010, 360) | 76×46 / 1 | 0 | Actual supply manifests and funded delivery tasks |
| MIL-08 | Medical and Welfare Center | (-910, 360) | 56×36 / 1 | 0 | Routine welfare and authorized medical care |
| MIL-09 | Facilities Workshop | (-820, 360) | 62×38 / 1 | 0 | Facilities maintenance and grounds work |
| MIL-10 | Community Emergency Training Center | (-730, 360) | 70×40 / 1 | 0 | Public assistance training and funded incident response exercises |
| PR-01 | Reception and Administration | (-1080, 55) | 92×44 / 1 | 0 | Intake, custody commit, public reception, discharge and reclaim |
| PR-02 | Resident Housing A | (-1080, -65) | 88×86 / 1 | 24 | 24 assigned sleeping spaces, dayroom, rest and routine |
| PR-03 | Resident Housing B | (-960, -65) | 88×86 / 1 | 24 | 24 assigned sleeping spaces, dayroom and routine |
| PR-04 | Health and Wellbeing Center | (-960, 55) | 88×44 / 1 | 0 | Funded infirmary, recovery and welfare |
| PR-05 | Food Service and Dining | (-1080, -160) | 88×72 / 1 | 0 | Institutional meals and Tray Rush |
| PR-06 | Laundry and Custodial Work | (-960, -160) | 88×72 / 1 | 0 | Spin Cycle and indoor Clean Sweep, linen and supplies |
| PR-07 | Learning and Recreation Hall | (-1080, -230) | 100×48 / 1 | 0 | Indoor exercise and purposeful recreation |
| PR-08 | Operations and Facilities | (-955, -230) | 83×48 / 1 | 0 | Funded maintenance and authorized staff support |

| Ground ID | Name | SW E,N | W×D | Use |
| --- | --- | --- | --- | --- |
| MIL-G01 | Parade and assembly green | (-1096, 665) | 420×32 | Ceremonial assembly and funded training |
| MIL-G02 | Outdoor exercise grounds | (-1090, 244) | 220×90 | Supervised fitness and training |
| MIL-G03 | Emergency assistance practice field | (-848, 244) | 188×90 | Scenario exercises and crew coordination |
| MIL-G04 | Shaded commons garden | (-850, 560) | 190×70 | Seating, canopy trees, rain gardens |
| MIL-G05 | Receiving apron | (-1012, 418) | 80×50 | Supply staging, pedestrian circulation |
| PR-G01 | Visitor forecourt | (-1080, 112) | 208×23 | Sheltered public forecourt and landscaping |
| PR-G02 | Outdoor recreation court | (-1078, 25) | 206×22 | Permitted exercise and fresh air |
| PR-G03 | Outdoor Clean Sweep courtyard | (-1078, -180) | 206×14 | Second authored cleaning zone |
| PR-G04 | Inner garden promenade | (-986, -66) | 20×86 | Shaded internal movement and landscape |

| Walk ID | Name | Width m | Centerline E,N |
| --- | --- | --- | --- |
| MIL-W1 | Fort Walk | 6 | (-1120, 680) → (-1108, 680) → (-1108, 320) → (-840, 320) → (-840, 650) → (-640, 650) |
| MIL-W2 | Barracks Walk | 5 | (-1108, 475) → (-640, 475) |
| MIL-W3 | Service Walk | 5 | (-1108, 345) → (-640, 345) |
| PRISON-W1 | Campus Commons Walk | 4 | (-1100, -100) → (-1090, -100) → (-1090, 45) → (-975, 45) → (-975, -235) |
| PRISON-W2 | Program Walk | 4 | (-1090, -75) → (-860, -75) |
| PRISON-W3 | Activity Walk | 4 | (-1090, -170) → (-860, -170) |

- **MIL-01 — Service and Administration Hall**: Floor 0 — Public reception and enlistment (0, 0, 24, 12), Interview and records (24, 0, 20, 12), Circulation (44, 0, 16, 12), Service desk and duty board (0, 12, 26, 12), Training administration (26, 12, 20, 12), Storage (46, 12, 14, 12), Briefing room (0, 24, 32, 12), Staff office (32, 24, 16, 12), Support (48, 24, 12, 12); Floor 1 — Command office (0, 0, 20, 12), Meeting room (20, 0, 25, 12), Circulation (45, 0, 15, 12), Roster and budget desks (0, 12, 30, 12), Staff workroom (30, 12, 18, 12), Records (48, 12, 12, 12), Readiness review (0, 24, 30, 12), Staff lounge (30, 24, 18, 12), Support (48, 24, 12, 12).
- **MIL-02 — Barracks 1**: Floor 0 — Sleeping bay A — 5 beds (0, 0, 16, 14), Sleeping bay B — 5 beds (16, 0, 16, 14), Sleeping bay C — 5 beds (32, 0, 16, 14), Quiet room / storage (48, 0, 16, 14), Common circulation (0, 14, 64, 8), Sleeping bay D — 5 beds (0, 22, 16, 20), Sleeping bay E — 5 beds (16, 22, 16, 20), Washrooms (32, 22, 16, 20), Lounge and wardrobe (48, 22, 16, 20).
- **MIL-03 — Barracks 2**: Floor 0 — Sleeping bay A — 5 beds (0, 0, 16, 14), Sleeping bay B — 5 beds (16, 0, 16, 14), Sleeping bay C — 5 beds (32, 0, 16, 14), Quiet room / storage (48, 0, 16, 14), Common circulation (0, 14, 64, 8), Sleeping bay D — 5 beds (0, 22, 16, 20), Sleeping bay E — 5 beds (16, 22, 16, 20), Washrooms (32, 22, 16, 20), Lounge and wardrobe (48, 22, 16, 20).
- **MIL-04 — Mess and Commons**: Floor 0 — Dining room (0, 0, 38, 14), Covered commons (38, 0, 24, 14), Serving area (0, 14, 30, 8), Circulation (30, 14, 32, 8), Kitchen (0, 22, 30, 12), Food stockroom (30, 22, 16, 12), Dish return (46, 22, 16, 12).
- **MIL-05 — Training and Fitness Hall**: Floor 0 — Indoor physical training (0, 0, 48, 24), Classroom (48, 0, 24, 24), Circulation (0, 24, 72, 8), Exercise briefing (0, 32, 24, 12), Equipment return (24, 32, 24, 12), Washroom (48, 32, 24, 12).
- **MIL-06 — Equipment Issue and Maintenance**: Floor 0 — Authorized issue counter (0, 0, 28, 16), Inventory processing (28, 0, 30, 16), Circulation (0, 16, 58, 8), Equipment storage (0, 24, 34, 16), Inspection and repair (34, 24, 24, 16).
- **MIL-07 — Supply Depot**: Floor 0 — Receiving and dispatch (0, 0, 34, 20), Storage hall (34, 0, 42, 20), Circulation (0, 20, 76, 8), Supply staging (0, 28, 44, 18), Inventory office (44, 28, 20, 18), Utility (64, 28, 12, 18).
- **MIL-08 — Medical and Welfare Center**: Floor 0 — Reception (0, 0, 20, 12), Consultation (20, 0, 20, 12), Staff (40, 0, 16, 12), Circulation (0, 12, 56, 8), Treatment and recovery (0, 20, 32, 16), Supplies (32, 20, 12, 16), Support (44, 20, 12, 16).
- **MIL-09 — Facilities Workshop**: Floor 0 — Maintenance shop (0, 0, 38, 18), Materials storage (38, 0, 24, 18), Circulation (0, 18, 62, 8), Utility and grounds office (0, 26, 32, 12), Equipment return (32, 26, 30, 12).
- **MIL-10 — Community Emergency Training Center**: Floor 0 — Classroom (0, 0, 36, 16), Briefing (36, 0, 34, 16), Circulation (0, 16, 70, 8), Emergency assistance practice (0, 24, 46, 16), Equipment staging (46, 24, 24, 16).
- **PR-01 — Reception and Administration**: Floor 0 — Visitor and reception hall (0, 0, 36, 16), Booking interaction zone (36, 0, 32, 16), Records office (68, 0, 24, 16), Internal circulation (0, 16, 92, 8), Discharge and reclaim (0, 24, 36, 20), Staff workroom (36, 24, 32, 20), Support (68, 24, 24, 20).
- **PR-02 — Resident Housing A**: Floor 0 — Housing cluster A1 — 12 beds (0, 0, 40, 30), Shared sanitation (40, 0, 8, 30), Housing cluster A2 — 12 beds (48, 0, 40, 30), Common circulation and shared rest (0, 30, 88, 12), Dayroom and seating (0, 42, 44, 24), Activity / reading area (44, 42, 44, 24), Quiet room (0, 66, 28, 20), Washroom and hygiene (28, 66, 28, 20), Support and circulation (56, 66, 32, 20).
- **PR-03 — Resident Housing B**: Floor 0 — Housing cluster B1 — 12 beds (0, 0, 40, 30), Shared sanitation (40, 0, 8, 30), Housing cluster B2 — 12 beds (48, 0, 40, 30), Common circulation and shared rest (0, 30, 88, 12), Dayroom and seating (0, 42, 44, 24), Activity / reading area (44, 42, 44, 24), Quiet room (0, 66, 28, 20), Washroom and hygiene (28, 66, 28, 20), Support and circulation (56, 66, 32, 20).
- **PR-04 — Health and Wellbeing Center**: Floor 0 — Medical reception (0, 0, 28, 16), Consultation / treatment (28, 0, 36, 16), Staff support (64, 0, 24, 16), Circulation (0, 16, 88, 8), Recovery and observation (0, 24, 44, 20), Clinical supplies (44, 24, 20, 20), Wellbeing room (64, 24, 24, 20).
- **PR-05 — Food Service and Dining**: Floor 0 — Dining hall (0, 0, 54, 28), Meal service (54, 0, 34, 28), Circulation (0, 28, 88, 8), Kitchen / Tray Rush (0, 36, 44, 24), Meal stock (44, 36, 24, 24), Dish return (68, 36, 20, 24), Cleaning and support (0, 60, 44, 12), Staff work area (44, 60, 44, 12).
- **PR-06 — Laundry and Custodial Work**: Floor 0 — Laundry / Spin Cycle (0, 0, 48, 24), Clean linen staging (48, 0, 40, 24), Circulation (0, 24, 88, 8), Janitorial store and issue (0, 32, 36, 24), Clean Sweep interior zone (36, 32, 52, 24), Staff workspace (0, 56, 44, 16), Reclaim support inventory (44, 56, 44, 16).
- **PR-07 — Learning and Recreation Hall**: Floor 0 — Indoor activity room (0, 0, 60, 24), Education / library room (60, 0, 40, 24), Circulation (0, 24, 100, 8), Community program room (0, 32, 44, 16), Hygiene (44, 32, 20, 16), Storage and staff (64, 32, 36, 16).
- **PR-08 — Operations and Facilities**: Floor 0 — Maintenance and utility (0, 0, 45, 24), Authorized staff area (45, 0, 38, 24), Circulation (0, 24, 83, 8), Facilities stock (0, 32, 43, 16), Administrative support (43, 32, 40, 16).

<a id="sec-8-8"></a>
### 8.8. Recreation, activity zones and exterior reservations

All eleven GDD activities map to an identified venue or access anchor. Golf is a compact nine-hole walking course of 400,000 m² at Sunset Links, par 35, with geometric tee and cup reservations. Miniature golf at Jardines del Sol has nine holes and par 23. Full course surfaces, obstacle/cup/tee geometry, accessible walking joins, terrain slopes and existing 20-minute gameplay cap require playtests; geometric routes do not certify gameplay. No changes to fee, prize, funding, equipment or timer contracts. Public activity and hosted scenario anchors are defined below. Dealer/social scenario anchors are location references only; no NPC, inventory or mission state fabricated.

| Hole ID | Venue | Par | Tee E,N | Cup E,N | Length m | Design |
| --- | --- | --- | --- | --- | --- | --- |
| GOLF-H01 | Sunset Links Golf Club | 3 | (-1110, -885) | (-1200, -915) | 94.87 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H02 | Sunset Links Golf Club | 4 | (-1200, -945) | (-1395, -900) | 200.12 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H03 | Sunset Links Golf Club | 5 | (-1425, -900) | (-1680, -750) | 295.85 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H04 | Sunset Links Golf Club | 3 | (-1650, -735) | (-1545, -765) | 109.2 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H05 | Sunset Links Golf Club | 4 | (-1545, -735) | (-1335, -780) | 214.77 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H06 | Sunset Links Golf Club | 4 | (-1350, -810) | (-1155, -870) | 204.02 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H07 | Sunset Links Golf Club | 5 | (-1155, -840) | (-1380, -690) | 270.42 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H08 | Sunset Links Golf Club | 3 | (-1410, -690) | (-1500, -690) | 90.0 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| GOLF-H09 | Sunset Links Golf Club | 4 | (-1530, -690) | (-1710, -705) | 180.62 | Compact walking course; tee/green/fairway reservations, terrain and ball physics pending |
| MINI-H01 | Jardines del Sol Mini Golf | 2 | (-1489, -284) | (-1486, -277) | 7.62 | straight |
| MINI-H02 | Jardines del Sol Mini Golf | 2 | (-1481, -284) | (-1478, -282) | 3.61 | bank |
| MINI-H03 | Jardines del Sol Mini Golf | 3 | (-1473, -284) | (-1470, -277) | 7.62 | ramp |
| MINI-H04 | Jardines del Sol Mini Golf | 2 | (-1489, -273) | (-1486, -271) | 3.61 | narrow passage |
| MINI-H05 | Jardines del Sol Mini Golf | 3 | (-1481, -273) | (-1478, -266) | 7.62 | moving gate |
| MINI-H06 | Jardines del Sol Mini Golf | 3 | (-1473, -273) | (-1470, -271) | 3.61 | bank |
| MINI-H07 | Jardines del Sol Mini Golf | 2 | (-1489, -262) | (-1486, -255) | 7.62 | straight |
| MINI-H08 | Jardines del Sol Mini Golf | 3 | (-1481, -262) | (-1478, -260) | 3.61 | ramp |
| MINI-H09 | Jardines del Sol Mini Golf | 3 | (-1473, -262) | (-1470, -255) | 7.62 | narrow passage |

| Activity ID | Purpose | Reference | E,N | Status |
| --- | --- | --- | --- | --- |
| ACT-FAC-088 | Basketball | FAC-088 | (-232, -1072) | Venue shell; station positions to be authored |
| ACT-FAC-089 | Tennis | FAC-089 | (-124, -1327) | Venue shell; station positions to be authored |
| ACT-FAC-079 | Pool and darts | FAC-079 | (1277, -61) | Venue shell; station positions to be authored |
| ACT-FAC-080 | Cage fighting, wrestling and gym | FAC-080 | (1395, -204) | Venue shell; station positions to be authored |
| ACT-FAC-084 | Bowling | FAC-084 | (-1533, -211) | Venue shell; station positions to be authored |
| ACT-FAC-090 | Miniature golf | FAC-090 | (-1479, -269) | Venue shell; station positions to be authored |
| ACT-FAC-073 | Arrival square | FAC-073 | (429, -1253) | Venue shell; station positions to be authored |
| ACT-FAC-082 | Hunting permit/submission | FAC-082 | (-325, 1082) | Venue shell; station positions to be authored |
| ACT-FAC-081 | Government services | FAC-081 | (-353, 1336) | Venue shell; station positions to be authored |
| ACT-FISH-LAKE | Great Lake shore fishing | South Lake Trail | (0, -820.18) | Trail access/approach; final safe station on bank or legal habitat pending |
| ACT-FISH-RIVER | Emerald River fishing | East Lake Trail | (496.975, -276.337) | Trail access/approach; final safe station on bank or legal habitat pending |
| ACT-FISH-COAST | Coral Strand fishing | ACCESS-OP-058 | (-220, -1494) | Trail access/approach; final safe station on bank or legal habitat pending |
| ACT-HUNT | Crown Ridge hunting trail | Crown Ridge Trail | (0, 560) | Trail access/approach; final safe station on bank or legal habitat pending |
| ACT-DEAL-01 | Dealer scenario 1 | FAC-072 | (-149, -1380) | Host reservation only; not a placed NPC or finalized operating station |
| ACT-DEAL-02 | Dealer scenario 2 | FAC-078 | (1173, -21) | Host reservation only; not a placed NPC or finalized operating station |
| ACT-DEAL-03 | Dealer scenario 3 | FAC-083 | (-1536, -269) | Host reservation only; not a placed NPC or finalized operating station |
| ACT-SOC-01 | Social gambling | OP-057 | (-174, -1264) | Host reservation only; not a placed NPC or finalized operating station |
| ACT-SOC-02 | Social gambling | FAC-079 | (1277, -61) | Host reservation only; not a placed NPC or finalized operating station |
| ACT-SOC-03 | Social gambling | FAC-046 | (-747, 1240) | Host reservation only; not a placed NPC or finalized operating station |
| ACT-SOC-04 | Social gambling | FAC-083 | (-1536, -269) | Host reservation only; not a placed NPC or finalized operating station |

<a id="sec-8-9"></a>
### 8.9. Import, integration and acceptance

Engineers consume the companion register as the exact planning manifest. Implement on DevMap, verify coordinate adapter, heightfield, water, voxel collision, entrances, stable identity and streaming first; then import Paradiso. Keep each route ID, property ID, unit ID, campus ID, facility ID, district ID and county ID stable. Instance and scenario records carry revision and canonical ownership rather than mapping by display name. No manual re-entry of geometry from a rendered picture. Avoid inventing Astratto API names; use verified ProjectRPG/Astratto existing placement/import interfaces or audited adapters.

**Gates.** Design QA: 10,000,000 m² vector coastline, four county polygons partition island, all 164 urban addresses unique, all 70 ownable IDs/empty zone plans retained, no mapped surface shell overlaps or shell-road/water corridor overlaps, 106 public routes linked geometrically to Route 1, all 164 shell entries direct geometric links, 18 campus buildings within campus and no overlapping mapped campus shells/paths, 18 campus entry links, 9+9 golf hole reservations. Gameplay QA is separate: 1m terrain mesh and roads, bridge/culvert grades, physical entrances/stairs, public facility doors/room clearances, simulation capacities, drainage, housing/tenant manifests, underground portals, security and other authored object interactions, operation and funding, NPC route execution, staffing and all prior GDD acceptance tests. A geometrically connected line does not prove a walkable path; a functional zone does not establish built furniture or engine behavior. No claim of engine validation. Keep engineering issues explicit; final geometry changes require a versioned map revision, not a silent mutation.

