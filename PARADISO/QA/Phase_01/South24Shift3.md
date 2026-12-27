# South · 0.0.2.4 · Shift 3 · Phase 1

Shadow, 26 December 2026. Working tree based on d3d02c1. Technical review only. The production gate remains open.

## River pass

I could trace the old Emerald River with a ruler. The [original bend](../../Renders/Shadow24RiverBefore/emerald-bends.png) and the [revised bend](../../Renders/Shadow24Bends/emerald-bends.png) use the same nadir camera. The [atlas](../../Renders/Shadow24Bends/atlas.png) and [camera register](Shadow24Bends.csv) cover the wider survey.

The [importer](../../tools/register.py) keeps every original station, water and bed level. Additional points follow the station tangents with lateral displacement capped by reach length and reduced around crossings. The survey and swimmer both use the generated path. Palm Canal retains provisional levels. BR-19 at E −750, N 345 sits 0.29361 m off the original Avista Creek axis, inside the 4 m channel. The interpolation retains that residual. The directive lists 18 reservations while the GDD also contains BR-19. Keep this visible for Phase 2.

| Measurement | Observed |
|---|---|
| Footprint and lake | 10,000,000 m² including inland waters, lake 600,000 m² at 65 m |
| Elevation | One summit at E −102.5, N 502.5, H 480 m |
| Boundaries | Four counties, 16 districts, 2,845,932.708 m² of urban envelopes |
| Mesh | 3,584 patches across four detail levels, 29,360,128 contact probes within 1 mm |
| Water | 14,320 triangle centres, 26,316 axis samples, 49,614 bank probes |
| Travel | 1.8 m player, summit through 16 districts and back, 17,142 m including 441 m swimming |
| Climate | 56 days, 1,906 transitions, seven presets, 100 strikes, 120 five-second steps at the hour 27 storm front |

The first cut left one wet outer probe on Emerald and two on Lutetia. The second pass reduced curvature and spacing. [Water measurements](water.json) show zero dry axis, wet outer or exposed inner failures at ±0.75 m about the nominal edge. Bank checks exclude a half-width plus one metre at original controls. The additional bend samples do not get that exclusion. The [terrain](terrain.json), [register](geography.json) and [147 route profiles](route-ground-grades.csv) reflect the same export. Three trailhead gaps carry forward to infrastructure review.

## Shared camera tools

AstrattoCam keeps normalized scores for cut logic and the existing reel format. Use Shot.grade5() for review. A negative value identifies a fixed ungraded camera. A full-body shot checks the head, both lateral margins and feet. Medium shots allow legs outside the frame. Close-ups allow intentional cropping. [Per-camera details](../../Renders/Shadow24Bends/framing.csv) show each active criterion.

EXSTRESS grades every retained image by luminance spread between the 10th and 90th percentiles and the fraction of samples at black or white. A spread of 40 luminance levels and at most 5% clipping earns full exposure marks. The weaker of framing and exposure sets the capture grade. Recorder low-detail flags cap it at 2.5. Fixed views receive exposure checks alone. A high score cannot establish artistic quality, correct geography or animation clearance. Best and worst times are relative to the take.

Run python PARADISO/tools/terrain.py then python PARADISO/tools/verify.py to regenerate. Run python PARADISO/tools/capture.py Audit --check for the camera, traversal, vegetation and weather checks. Use a new pass name to preserve each take.

## Visual review

The [river aerial](../../Renders/Shadow24Bends/emerald-bends.png) replaces abrupt corners with a continuous sweep. The fixed [bank view](../../Renders/Shadow24Bends/emerald.png) catches a trunk near the centre. The first automatic [river camera](../../Renders/Shadow24Bends/cam-emerald.png) scored 4.91/5 but missed the water entirely. That view failed visual review. The revised camera looks down from 78 m above the sampled water surface, along the river tangent.

The 19-view survey retained 76 pictures on a GTX 1050 Ti at 1280×720 High. Process RSS peaked at 641.30 MiB. The first rendered frame took 8.84 seconds with other work running. Ten frames with readbacks are insufficient for a sustained performance claim. [EXSTRESS](../../Renders/Shadow24Bends/EXSTRESS.txt) and [timings](../../Renders/Shadow24Bends/timings.csv) are available for inspection.
