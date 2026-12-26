# PARADISO · Phase 1 review

26 December 2026 · Alpha 0.0.2.4 · Map 3.2 · Shadow, Astratto South

The working tree started at fb3ceb8. Technical checks cover the island and player. Production approval remains open.

The isolated Map 3.2 rebuild reproduced all 49,559,195 bytes of the shipped terrain file. The [terrain report](terrain.json) now identifies the verified build. Editable source fields live under [source](../../source). The game loads [terrain.pdt](../../../game/src/main/resources/maps/PARADISO/terrain.pdt) with the [geographic register](../../../game/src/main/resources/maps/PARADISO/geography.geojson).

## Geography and movement

| Check | Result |
|---|---|
| Vector footprint including inland water | 10,000,000 m² |
| Mount Paradiso | E −102.5 m, N 502.5 m, H 480 m |
| Great Lake | 600,000 m² at H 65 m |
| Counties and districts | 4 counties, 16 districts. City envelopes cover 2,845,932.708 m² |
| Terrain | 896 patches at four detail levels. Edge pairing, winding and projected area passed on all 3,584 meshes |
| Contact | 29,360,128 full-detail triangle probes within 1 mm. 576,265 indexed rock support faces |
| Water | Six channels, 25,711 quarter-metre stations, 12,900 triangle centroid and winding tests |
| Player | 1.8 m body, 1.65 m eye. Entered and exited Great Lake, stopped at a trunk and slid around it |
| Continuous circuit | Summit to Octavia, Ventura, Paradise City, Suerte and back to the summit. All 16 districts, 17,122 m including 438 m swimming |

The first circuit drifted 0.5 mm in one metre. Summing accepted displacement from each frame origin fixed it. The second stopped near E −556.5, N 648.625. The planner now probes each of the player's 48 collision steps per metre so thin rock faces cannot fit between the samples. The final walk kept exact horizontal station checks.

The [water survey](water.json) measures the bed against the waterline. The largest offsets occur where channels cut through the shore. Away from river mouths the maximum vertical difference was 35.4 mm on the coast and 14.8 mm at the lake. No dry channel axes, wet outer banks or exposed inner banks were found at the tested offsets. The independent [route survey](route-survey.json) retains the three short trailheads for Phase 2. No grades or GDD coordinates were moved.

## In-engine evidence

[Baseline cameras](Shadow24Base.csv) and [survey cameras](Shadow24Island.csv) record E, N, eye elevation, yaw, pitch, FOV, time, upload volume and mesh residency. The first overhead used automatic weather and clouds obscured the northeast. The clear-weather repeat exposes the whole coast. Compare the projection with the [atlas](../../Renders/Shadow24Island/atlas.png).

| View | Captures |
|---|---|
| Overhead | [Automatic](../../Renders/Shadow24Base/overhead.png) · [Clear](../../Renders/Shadow24Island/overhead.png) |
| Approaches | [North](../../Renders/Shadow24Island/north.png) · [East](../../Renders/Shadow24Island/east.png) · [South](../../Renders/Shadow24Island/south.png) · [West](../../Renders/Shadow24Island/west.png) |
| On foot | [Summit](../../Renders/Shadow24Island/summit.png) · [Great Lake](../../Renders/Shadow24Island/great-lake.png) · [Emerald River](../../Renders/Shadow24Island/emerald.png) · [Shore](../../Renders/Shadow24Island/strand.png) · [Canal](../../Renders/Shadow24Island/canal.png) |
| AstrattoCam | [Summit](../../Renders/Shadow24Island/cam-summit.png) · [Lake](../../Renders/Shadow24Island/cam-lake.png) · [Canal](../../Renders/Shadow24Island/cam-canal.png) |

The [EXSTRESS review](../../Renders/Shadow24Island/EXSTRESS.txt) recorded all 14 views and scored each scout view 1.00. The still survey took 69.8 s and reached 654.53 MiB process RSS on a GTX 1050 Ti at 1280 × 720 High. Initial mesh upload was 79,878,976 bytes. The [first timings](../../Renders/Shadow24Island/timings.csv) include a 467.59 ms overhead result. The native timer can repeat a previous result while the driver is busy. Later reviews count consecutive identical sets of GPU pass times only once.

The [96-frame unpaced repeat](../../Renders/Shadow24Profile/timings.csv) produced no fresh post-warm-up GPU readings for three views. Disregard the corresponding last-frame GPU values in the camera CSV. A [paced repeat](../../Renders/Shadow24Timers/timings.csv) with 28 ms idle between submissions returned 48 distinct timer readings per view after 24 warm-up frames. Median GPU times were 13.70 ms overhead, 14.47 ms on the atlas, 12.26 ms on the summit and 11.96 ms at the canal. These are GPU costs under paced capture. Interactive throughput remains unmeasured. Loading the map and fields took 15.25 s and the first frame took 4.26 s.

## Team review

- Leslie Mills checked wind weights and root attachment on 30 meshes. EXSTRESS retained 11 storm samples each at [Cascade](../../Renders/LM24Wind/cascade.png) and [Coral Mile](../../Renders/LM24Wind/coral-mile.png). The island carries 13 plant types including silver thatch, heliconia and beach sunflowers.
- Aaron Rogers tested [275 catalogue entries on six bodies](../../Renders/South24Wardrobe/fittings.csv). The [street lineup](../../Renders/South24Wardrobe/street-front.png) shows the corrected waist shading and jersey cut. These studio stills cover 32 outfits and leave animation clearance open.
- Andrew Horton recorded strike 191 [before](../../Renders/Andrew24Bolt/strike-sheet.png) and [after](../../Renders/Andrew24Horizon/strike-sheet.png) the cloud fix. The adjacent-row brightness jump during the flash dropped from 12.68 to 0.74. The dark final sample still triggers the EXSTRESS blank detector.
- The integrated island checks passed, including 56 simulated days, seven presets and 100 strikes. The offline game jar built. All eight RigTest and five CoastalWeatherTest cases passed when compiled separately. A normal test compile encountered 11 errors in Navigation026Test and Navigation027Test against the current RouteBook API. The navigation tests and production AI code remain untouched.

## Reproduction from the project root

Use a fresh capture name for each run. Keep the full game and render queue on the same workstation.

```powershell
python PARADISO/tools/verify.py
python PARADISO/tools/capture.py IslandAudit --check
python PARADISO/tools/capture.py IslandReview overhead,atlas,north,south,east,west,summit,great-lake,emerald,strand,canal,cam-canal,cam-lake,cam-summit --compact --compile --weather clear --frames 16 --profile
python PARADISO/tools/capture.py IslandTimers overhead,atlas,summit,canal --compact --compile --weather clear --frames 72 --profile --pace-ms 28
```
