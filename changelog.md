# DarkProject Changelog

## Alpha 0.0.2.3 - In progress

Developer: Hoodie

Team at Astratto North: Jon Smith (ragdolls, blood, gore), Howard Jenkins (daily life, economy), Todd Williams (raids, police).

### Street sales and drug warrants
- Added a corner seller outside the Kinfolk compound. He carries two packets, restocks from the crates inside and puts his takings in the crew's account.
- Residents buy, refuse or report according to their temperament. Crew members never report.
- A refused offer is a tip and never a charge. Police watch the corner and need a sale and a restock trip before a warrant is signed.
- Added five Kinfolk residents: eight work inside the compound, one works the corner.

### Skipped time
- Sleeping, jail and other time skips now run in ten-minute steps, so every hour and day is processed. Wages, meals, taxes, rent and restocks were settled once per skip before.
- Crews now buy replacement stock with their own money.

### Cleanup
- Removed unused methods, constants, fields and imports, found by tracing what the compiled game can reach from `rpg.Main`. Includes the old floor traps, the old waypoint router and the old seating calls.
- Stripped 634 old version tags from comments in 111 files; the compiled classes of those files are identical.
- Files other work has open are still to do.

### Police reports
- A phoned report goes to an officer whose district it is (`Law.report`). It used to be thrown out when the officer who picked up was from the other one. Compiled, not yet seen in a run.

### Daily life and economy (Howard Jenkins)
- Home meals are bought from the General Store (`Households.groceries`), rent is weekly, and the police and clinic budgets are funded from a reserve and a daily appropriation.
- The Family's turf fights send the two lowest ranks, off work, never in a game's first hour, and end within 30 m or 240 s. The underboss used to go, on every new game. Compiled, not yet seen in a run. The distances and times are ours, not the GDD's.

### Police raids (Todd Williams)
- People who have given up, or who run with empty hands, are no longer lawful targets. Officers judge a gun they have seen, not one in a pocket. Passed in one run.
- Officers on a raid are no longer turned back to their station when the target is outside their district. Not yet seen in a run.

### Ragdolls (Jon Smith)
- In the lab only, not in the game: soft joint stops, drag in dead joints and smaller steps on hard landings took clean deaths from 1 of 10 to 8 of 10. Explosions still add energy.

### Tools
- Game runs now queue first come, first served (`tools/one-game.sh`, `tools/quick/queue.sh`), and `tools/quick/city.sh` waits for a compile to finish before it copies the build.
- `tools/quick/watch.py` lays a run's pictures out as film strips and rejects empty ones.

### Test status
- What a player sees is now the test, not only the checks. 20 of 33 pictures from five runs (`cd4`, `cd5`, `ll1`, `lm1`, `lm2`) were empty haze, so no raid has been properly seen yet. Cause: the town is only drawn round the player, who was parked elsewhere. `ll2` brings the player along and has no empty pictures. It passes 11/11 and is not accepted: staff stand in shops with no customers.
- `cornerDoor` (raid from a signed warrant) finishes: 14/14, 16/20, then 20/22 as checks were added. Not accepted: all six tactical officers were inside before the knock in every run so far, and stricter checks caught two people shot with empty hands in `cd3` (none in `cd4`). Not run on several seeds yet.
- `cornerRaid` (the whole chain) reached MUSTER and ran out of time, 7/8. The seller's offers were all refused; both sales were walk-ups.
- `cityMonth` (30 days, fast simulation, one seed) went 17/21, 19/22, then 22/22, but is not accepted: the town still ends 31% richer and is not levelling off, and the clothing shop nearly fails. One watched morning (`lm2`, 7/7, to 07:45): 8 walked to work and arrived, 11 on the way, none stuck or circling. The run before it reported people circling; that was the check measuring wrong. Lunch, evening and night are not done.
- The cleanup removed three fields that were still written to; they are back and a full rebuild compiles.

## Alpha 0.0.2.1 - A Shore Thing

Developer: Shadow

- Began PARADISO Phase 1 from GDD 5.0, Map 3.0 §8.2. Reconciled every printed boundary and channel vertex with the project's full-precision metric geometry at 7af3b9e. Preserved the conditioned elevation, land cover, lake and water surveys independently of the old site register. Imported current names by stable ID.
- Added a reproducible geography import with checks for area, winding-independent vertex agreement, county partition, district coverage, drainage direction, lake and ocean junctions. Recorded the vector and inherited raster measurements separately in PARADISO/QA/Phase_01/geography.json.
- Adopted a provisional west-to-east managed water surface of 10.0 to 9.7 m with 1.5 m depth for Palm Canal. Its four control points and 12 m width are fixed. Culvert grades remain a later infrastructure decision.

## Alpha 0.0.2.0 - Nerves of Steal

Developer: Hoodie

- Rebuilt the gunstore around a scrollable catalog, configured voxel models, itemized bundles, ammunition, fit previews, action feedback and tax-inclusive payment totals. Factory purchases display the factory build. Buy & Equip selects the next draw without brandishing a weapon in the store.
- Updated the 27 factory models, mechanism-specific reload poses and meshes, recoil recovery, idle movement and holster transitions. Divided shotgun impulses across pellets and applied them at the struck region throughout the transition to ragdoll physics.
- Reworked the recorded firearm mix with a low-frequency rumble filter, attack emphasis, filtered reflections and longer automatic-fire crossfades.
- Constrained blood emitters to the visible limb and torso dimensions. Kept the original hit volumes and fluid system.
- Restored the arrest overlay through booking, reframed the ending cameras and updated title treatment. Refreshed locker, clothing, wardrobe and food counter layouts.
- Prepared loading art during the menu, dispatched music at the start of the reel and added frame updates between preload batches.
- Packaged the supplied coastline artwork and redesigned the title menu. Added the Paradiso DMV creator and a license.png portrait per newly created interactive profile.
- Added `dark.social.Temperament`, the 19 temperament records T01 to T19 with flee and fight dispositions, a preferred objective, bias strength and a bravery class (Cautious 0.20, Ordinary 0.45, Resolute 0.70, Trained 0.85). Each resident's temperament comes from their trait word and a seed on their id, so nothing is saved and it never changes with a job. Officers draw from Steady, Reserved or Dutiful, and soldiers and SWAT from Resolute or Unyielding. Non-zero dispositions get a seeded offset of up to ±0.05
- Derived `Social.temper` (conversation tone) from the temperament instead of a trait table
- `AiSystem.bravery` now averages the role baseline with the temperament's bravery factor
- Hold-up odds now shift by temperament: flee moves by 0.25 × (flee − 0.35) and fight by 0.25 × (fight − 0.10), then the three are renormalised
- `Alarm.temperamental` sends witnesses who become alarmed at blood or a body down their temperament's objective. Withdraw leaves without reporting, Observe stops to stare for 6 s then reports, Defend and Defuse walk to within 2.5 m of a body, Confront reports angrily, and Continue or Own goal call it in calmly. Report and Comply keep the frightened default. Counts are kept in `Alarm.leanings`
- Expanded hold-ups (`dark.events.Holdup`). A held aim freezes the resident for up to 7 s under an EVENT duty with raised hands. After that they decide, and a lifted aim scares them off after 1.2 s. The answers are COMPLY, BREAKDOWN (2.6 s of crying with hands over the face, then the hand-over), FLEE, CALL (runs until more than 10 m away and over 3.5 s have passed, then stands with a phone to the ear, files the ROBBERY report and commits RobberyCalledIn), FIGHT and DRAW (equips a carried firearm and turns hostile). The split takes the base three-way odds and divides them by temper, carried firearm, health and help nearby
- Replaced the KLASP armed action Lower weapon with Dismiss, which holsters and lets the resident go with a relation penalty. Dismiss is exempt from the action cooldown. Added `Holdup.robAs` so checks can force an answer
- Added `Actor.handsUp`, `sob` and `phoneEar`, eased in AiSystem and posed in Rig: hands open beside the head with a tremble, both hands over the face with a heave, and the phone along the jaw (no head bow)
- Fixed AE-00954: the Brain fight leash (26 m from spawn) dropped a hostile resident's fight the moment it started, even with the foe 3 m away, and the resident then hid with the gun out. The leash now applies only to a chase (foe more than 8 m away)
- Fixed AE-00955: a resident's eat or drink work stayed active through a hold-up. The freeze and the start of a robbery now cancel it
- Fixed AE-00956: the shout gesture took the main hand even while a phone was up, holding the phone out at arm's length. Speech gestures now leave the phone hand alone
- Added checks: `holdupReactions` covers the freeze, Dismiss, breakdown, call and draw, with pictures. `temperaments` checks that all 19 are held by someone in town, that the sworn carry trained archetypes and that timid and hard residents get different hold-up odds. Added the `TemperamentTest` unit test
- Replaced the world snapshot save with a record of changes (schema 2). Saves keep the player, flags, ledgers, cases and people or fixtures that differ from a baseline taken at world start. Routes, goals, sightings and unheld positions are no longer written
- Added a town rebuild on load. Residents are placed by schedule on clear floor without overlap, the garrison takes its posts for the hour and street population is filled immediately
- Kept positions for people in custody, unconscious, deployed, returning from deployment, under treatment or targeted by the active task
- Changed the load position to the cell, a valid safehouse or the hospital
- Added persistent one-time flags and migrated the wallet seeding and officer snack markers to them
- Added persistence budgets of 150 loose items and 16 bodies, with exemptions for evidence, weapons, drugs, player property, authored residents and victims in open cases. Removed goods leave through the item ledger
- Added complete writes through a temporary file, a backup of the previous save and recovery from a damaged file
- Blocked manual saves during officer holds, quick-time events and grapples
- Kept loading of schema 1 saves, with a real 0.0.1.9 save as the regression fixture. That file went from 2493 KB to 1202 KB when saved again
- Added save checks for three times of day, kept consequences, old and damaged saves, custody and a separate process. Added checks for bodies at sea, jail clothing and stolen clothing at booking
- Corrected the arrest check, which charged a $150 fee to an empty Checking account when run alone, and the recall check, which measured distance to the soldier's next duty instead of their post
- Gave each person a fixed offset for shift and bed times, so the town no longer changes activity together. The busiest three seconds fell from 85 people to 14 or fewer
- Counted only roaming visitors toward zone occupancy. Locals at work had been filling park slots. Plazas, parks and beaches now draw more people in dry daylight and fewer in rain
- Limited visitor arrival points to places reachable without passing a locked door, with the pavement outside as the fallback
- Filled the street population when a world starts and after the player sleeps. Residents also move to where the hour puts them after sleep
- Added an eating state with seat selection, a walk to the seat and a clear spot when no seat is free. Meal trips now time out on lack of progress instead of total walking time
- Moved hunger to the game clock and spread it across people after long time skips
- Made work spots exclusive. Staff skip occupied spots, colleagues' posts and leisure points, and search wider around crowded posts
- Made chat partners stop, face each other and answer. Nearby people no longer repeat a line heard in the last 25 seconds
- Released a seat beat as soon as someone else takes the seat, and turned idle people away from walls
- Gave a quarter of residents a cigarette pack and a timed craving. Breaks alternate between reading and drinking, and sunbathing takes priority on a sunny beach
- Raised the hips over the planted leg at a walk with a faster hip spring. The standing knee now bends 27 to 30 degrees on most walks and 36 on Masculine. Added that angle to the motion report
- Fixed officers looping between arrived and not arrived when the last known position is unreachable. The nearest reachable spot now counts and the search starts from there
- Lead medics now walk until a trailing partner catches up, for up to 10 seconds per patient
- `alliedWatch` now treats every officer as an ally whatever their department. A stray round between Town and City Police was handled as an assault, and both officers fought to the death
- EMS now pulls the nearest crew off body collection when a living casualty has nobody coming and no crew is free. Crews already bagging or carrying finish first
- Added group conversations to the leisure spots. Three or four people are claimed together, stand in a ring, take turns speaking and react to the speaker. Topics follow nearby police activity, cloud cover, sun and the hour. Anyone reading, checking a map, taking photos, texting or standing at a fixture can be pulled in, and nobody is moved to their next stop mid-conversation. Smokers, sunbathers, dog walkers and seated people are left alone
- Smoking no longer takes a resident below half health, and residents under 70% health do not light up. One cigarette costs 6 health and the frailest resident has 10, so the new smoke breaks were killing people. The player cost is unchanged
- Added groupScenes and smokersLive to all020
- Corrected three check setups. Takedown trials revive their officer if an earlier section killed them, melee rings are cleared of bystanders, and the medic is spoken to at their post
- NPCs no longer lead firearm shots with the bow's flight time and drop. At 18 m they were aiming about 1.7 m ahead of a runner, which put rounds into bystanders. Aim now trails a moving target by 0.05 s
- Officers and soldiers now recheck the line of fire along the barrel before every round, including the rest of a burst
- Fixed the burst rifle starting a new burst on its last round, which emptied the magazine
- `ai_disabled` now stops anyone already walking. Sparring partners were drifting off their mark during melee checks
- The chaos check no longer counts an officer lying dead as stuck
- Added gunlines, which covers aim at a runner, holding fire for a bystander and burst length
- Raised the run speed from 6.0 to 9.5 m/s for dogs and from 5.0 to 8.5 for cats. Both were slower than a sprinting player at 8.2
- The player's own pet now uses the companion follow position and runs from 2.8 m behind. It used to walk until it was 9 m behind
- Animals re-route a moving goal once it has shifted 15% of the remaining distance, with a 0.4 m floor. At a sprint they were re-routing about 20 times a second and barely moved
- Far-side animal legs now draw at 80% brightness and each lower leg segment at 90% of the one above. Four legs of one colour had merged into a block
- Added animalGaits, which films every dog and cat coat side-on at a walk and a sprint and checks they are back beside the owner 4 seconds after the owner stops
- The EMS kit check now expects one kit per patient treated, since the rest of the town can be hurt while it runs
- A resident's bare-handed blow no longer kills somebody already knocked out. The next punch of a combo was landing on the body. Players can still finish someone who is out cold
- Burglars on their way to a job only react to an officer within 25 m of the door. One gave up 73 m away because an officer was passing
- The knockout check now sets health after the fall, which restores it to 1
- Added emsTriage, which sends every crew out on the dead before somebody goes down alive
- The medic pair check now fails when a separated partner goes 3 seconds without closing the gap
- Corrected three checks. The two-incident check waits for a witness, the uniform check compares trousers and caps because both departments share the county shirt, and the leisure check watches the whole town for longer
- Added townWatch, which samples every awake resident and records statues, pacing, spinning, overlaps, lost routes and repeated lines. Added townRhythm limits and the homeward route check
- Updated GDD.md to 0.4.3 with the save model. Added a generated design matrix with validated source and check references
- Officers carrying a gun with a weapon light (every sworn officer and soldier) now draw it with the light on for night rounds instead of taking a torch, in rain as well. A torch already in hand is packed away. The gun goes back on the hip at dawn, indoors or when a fight starts (`AiSystem.nightTorch`, `Actor.beamOut`)
- Added weapon lights to stealth. The bearer is lit to 0.8, and anyone inside an 18 m, 14 degree cone in front of the gun is lit to up to 0.9 (`Stealth.beamOn`, `Stealth.beams`)
- Officers with no duty now walk over to a loose firearm they can see within 15 m and put it in the evidence locker, one officer per gun. Before, only an officer standing on a gun at a scene secured it
- Moved resident conversations from the old dialog box onto the KLASP prompt. The resident speaks the line overhead and the replies take the interact, special and negative keys, three at a time with More when there are more. Walking 6 m away, looking at someone else or being taken into custody ends it. Replies that lead nowhere return to the top, as the box did. Menus, shop boards, offers and the pause menu still use the box (`Social.converse`, `Hud.open`)
- A conversation started by an NPC (an officer's questions, an adversary's recognition) owns the prompt without the player locking on
- Added murderCase, an unwitnessed knife killing between two residents that a passer-by later finds. It checks the report, the detective's scene work and canvass, that the evidence names the real killer, the arrest, and that the case and tape come down afterwards
- Added emsJudgement. It checks that a crew stages 25 m back from a casualty while shots are going off nearby and goes in once it is quiet, and that a medic calls a head-shot resident beyond help without spending a kit
- The gunlines check now removes its shooter and bystanders. An armed civilian left in town was shooting during later sections, which broke the pet and walk checks
- The ballistics interview now picks an officer who is awake
- Rebuilt the gun parts catalogue (`dark.item.Guns`). There are now 18 part slots (barrel, frame, slide, handguard, grip, foregrip, stock, irons, optic, light, laser, magazine, magwell, muzzle, trigger, bolt, saddle, tube) and 31 parts, each with its own class list. Handguns get slides, frames and magwells but no stocks, foregrips or bolts. SMGs and assault rifles get no slides, pistol frames, magwells or competition triggers. Snipers skip foregrips, lights, frames, slides, magwells and triggers. Shotguns get tube extensions, saddles, lights, stocks and a choke, with no optics, foregrips, bolts, slides or triggers. LMGs get no pistol parts, slides or magwells
- Each part carries multipliers for damage, range, spread (overall, aimed and hip), recoil, handling, rate, magazine and noise, plus a flat magazine addition and a zoom
- Added `Guns.Profile`, the one effective weapon profile folded from the model and its fitted parts. Damage, range, spread, recoil, handling, fire interval, magazine size, noise and zoom are all read from it by combat, sound, reloads and the shop card
- Firearms now takes recoil from the profile and multiplies reload time by handling. The fire interval and the magazine size also come from the built gun
- Added prerequisites: a weapon light needs the tactical frame on a pistol, and the tactical handguard on an assault, small or tactical rifle, which a rifle foregrip also needs. `Gunsmith.fit` fits the whole bundle in one payment, and `Gunsmith.remove` takes off everything that depends on the part as one set. Each is all or nothing, including pack room
- Removed the paid upgrade level (UPGRADE_*, `Guns.upgrade`, `Gunsmith.upgrade`). `Guns.mods` migrates older guns: a light on the laser mount moves to the light slot and the old upgrade key is dropped
- Added `Guns.card`, which gives Damage, Accuracy, Handling and Range out of 10, calibrated across the catalogue so the extremes sit at 1 and 9.5. Also added `fireStyle`, `calibre` and `slots`/`parts`/`missing`/`dependents`
- Stocked every new part at the Gunstore (3 each, at 60% cost)
- Rewrote `GunstoreScreen`. The tabs are Bundles, Sidearms, Longarms, Ammo & Equipment, Modify and Range. Gun cards flip with a squash animation from the front (owner tag, side-on model, quote and stock, four bars with gains and losses) to the technical side (magazine, held ammo loaded/reserve, fire style, brand, calibre, ammunition, reload, what the class takes). Buy & Equip, Buy Max for ammo (limited by stock, pack room and money), and Modify with Attachments (only the gun's own slots, a preview with the part on and predicted bars, bundle prompts) and Cosmetics. Four ready-made bundles are bought as one purchase
- Rewrote `LockerScreen` as a standalone armory screen. It has a header with carry meters, four carry-slot cards, a pegboard rack with row scrolling, a belongings shelf, a detail panel (preview, serial, owned/unowned tag, loaded pips, fitted parts, bars), an animated selection frame and a fade-in. The pick follows a moved gun
- `GunModels` now draws every fitted part on the gun:
  - railed handguards, foregrips (vertical and angled) and rubber or ergonomic grips
  - padded butt pads, compensators, chokes and side saddles of shells
  - bolt knobs, match irons, holographic and prism sights
  - pistol tactical frames, ported and lightened slides, flared magwells and extended magazines
  - longer and shorter barrels, folding stocks, extended magazines and drums
- `Spec` now carries the model id and its parts
- Modelled the Model 580 pump as a farmhand's shotgun: a blued receiver with an ejection port, a long barrel with a brass bead, a near-full-length magazine tube with a clamp, a ribbed walnut pump, and a straight walnut stock held at the wrist with no pistol grip
- Added `rpg.render.GunHolds`, a hold per model. It sets the carry position, the support hand's reach (measured from the model to the middle of its pump or handguard), cheek height, cant, recoil kick and the action worked after each shot (pump stroke, bolt throw, lever flick). Handguns each get their own stance, push-out distance and cupping. `Actor.gunShotAt` drives the kick and the cycle
- Squads have a Family doctrine. Anyone on the Mafia's books backs the rest of the crew, and the anchor holds at 7 m. Squad membership and ally counts now cover teammates fighting anyone in the same group (targets within 8 m), not just the same single target
- Added bounding overwatch. A flanker with a gun waits, for at most 2.5 s, until a squadmate in sight has fired in the last 1.6 s ("Cover me!"). A support gunner in position reports "laying down covering fire"
- `Firearms.armedThreat`: anyone with a gun out pointed at the shooter or at the police no longer counts as a bystander in the officer's line-of-fire checks. A crew standing together had been shielding each other completely
- A round now only hands a body to Sydney if it deals at least 18% of the victim's health, or the victim is already reeling. A lighter hit sets a 0.55 startle flinch instead
- Bullet strikes now use per-surface banks (`impact.concrete/dirt/glass/water/soft/metal/wood/flesh/ricochet` from `sounds/impacts/`). Each falls back to the old banks while it is empty. Glancing rounds off stone or steel play a ricochet
- Fixed the hip spread, which had widened by 1.4×. Hip spread is the model spread times the parts' hip multiplier again
- When an amateur burglar finds the till empty, they now search up to six spots around the shop before leaving. That outlasts the 30 s entry delay, so the alarm catches them as intended
- Renamed the old fantasy-era NPC roles: VILLAGER is now CITIZEN, LAWMAN OFFICER, HEALER MEDIC, BEGGAR VAGRANT, CARTER DRIVER and CRAFTSMAN TRADESPERSON (also `lawmanFor` to `officerFor` and the matching words in comments). `Npc.Role.parse` still reads the old names in data. darkproject.json is updated
- Added the `shootout` stress check: five officers and five Family men with ten different guns. It grades firing on both sides, cover, flanking, covering fire, Family squad orders, friendly fire, strays and resolution, plus Sydney: heavy hits stumble, light hits mostly don't, people get back up, and people move or take cover after being hit. It shoots an overview, two close shooters and a stumble
- The murder case now runs last in the stress set
- Added gun action states. `GunModels.build(spec, open)` draws a pistol's slide run back off a bared barrel (the model lengthens at the rear, and the grip point moves with it so the gun stays in the hand), a pump drawn back down the tube, and a bolt handle lifted and pulled with the bolt body showing. `ItemModels.phased` caches phases 1 to 3, `GunHolds.phase` picks one from the shot clock, and `Gfx.drawGun` draws it. A pistol slide cycles in 90 ms and locks back when the gun is empty; pumps and bolts follow the hands' cycle
- Added `Fx.casing`. Self-loaders throw brass from the port 20 ms after the shot, pumps and bolts at the middle of the stroke, and shotgun hulls are red. Revolvers keep their empties
- New model detail: pistol compensators, a high-power scope (a longer tube, a wide objective bell, turrets), tube extensions with a cap and clamp on the lever gun and the twin-tube, and a hinge block for folding stocks. Under-barrel parts clamp to the handguard or, on guns with none, to the receiver's front, so they no longer hang in the air. A short barrel no longer fits the snub revolver
- Added the `gunModelStress` check (all020). Every model is built bare, with each part on its own, with its full kit in all three finishes, and at all four action phases: 1,884 builds in total. Each must hold together as one piece (26-neighbour flood fill), every part must change the model (the competition trigger is internal), the grip must sit in solid voxels, the length must stay under 150, and pistols, pumps and bolts must open while nothing else changes shape. It also shoots a sheet of all 27 guns fully kitted
- Squads now split gun crews into alternating support and flank duties. Guns are crossbow-family items, so every gunman had been treated as support and nobody flanked. A fit, loaded gunman with squadmates now follows the order before diving for the nearest cover
- A round that wounds now hands the body to Sydney whatever its impact against stability. The push scales with the wound: J = 40 + 110 × min(1, 2.5 × damage / max HP)
- Added `rpg.ai.FightTalk`, gunfight lines read off what is happening. A squadmate who sees one of theirs drop calls it by name ("Officer down!", "They got Lucia!"). The shooter calls a hit or, when it was the last of them, calls the fight over. Someone back on their feet after a round says so. Flankers call their position and support gunners call their covering fire. Lines differ for police, the Family and anyone else, with a per-speaker cooldown
- EMS: `Ems.callIn` no longer falls back to "a caller" after `CALL_DELAY` for every scene. `Ems.witness(scene)` looks for a bystander within 25 m with line of sight to a casualty. Excluded are casualties, the attacker, anyone fighting, the downed, people in custody and Family members. The witness is recorded in `Scene.seenAt/seenBy`, and the call goes out `CALL_DELAY` after that under the witness's name. `Remains` body reports exclude the same people
- Added `City.knownName(speaker, subject)`. It returns the player's name per `reportName`, and an NPC's name only when the two have any regard, share a badge, are both Family, or the speaker is police and the subject is named on record. Gore's "own work" lines, Adversaries' grudge lines and FightTalk use it and fall back to nameless lines
- The union steward no longer quotes the 5% figure
- `Roles` word queue (`Word`, saved under "word"). `discover` no longer texts the player, except from a non-Family giver who is introduced or not a stranger, 30–90 game minutes later. `entryDone` no longer rings at once: the Family sends word in person after 20–60 minutes, others message and ring after 45–150 minutes. Promotion notices work the same way. `updateWord` (City tick) delivers in person when the sender can see the player within 8 m. Family word waits for `messenger()`, a Family member within 10 m who can see the player, with no officer within 30 m and no stars. `pendingWord()` is exposed for checks
- Squads: added `Squads.inTouch` (within 3 m, police within 40 m by radio, or a clear eye-to-eye line within 16 m). It replaces the vision-cone `canSee` in squad membership and `CombatTactics.allies`. Gun crews hold range: the anchor holds its spot, support stands 3 m off the anchor, and flankers go to ±55° round the foe at 8–16 m. A gunman who has reached an anchor or support spot with the foe in view now fires
- `Npc.combatant()` includes Family members (`Squads.family`, cached for 2 s), so civilian dread no longer makes them flee or hide mid-fight. `PoliceArms.lethal` also flags anyone carrying a firearm whose crewmate (`Squads.crew`) fired on police within `SHOT_MEMORY` and is within 25 m
- Sydney weapon knock-loose: the weapon skids 0.7–1.2 m clear of the body along the hand's line, unless a wall is in the way. The rising NPC re-takes it only within 1.2 m and with nobody else standing over it (previously 3.5 m, instant). The "Disarmed!" floater and `environmentalDamage`'s damage number are removed
- `Brain` fight logic now calls `PoliceArms.ready(n, t)` before `tactics.move`. Previously any manoeuvre (cover, flank, anchor) returned first, so officers never swapped the baton for a firearm while moving. In the 5v5, all five officers now fire: a 33 s fight with 39 hits across, no friendly fire and no stray hits
- `CombatTactics.occupied` spacing widened from 1 m to 1.4 m, so two fighters no longer claim the same corner and overlap; a stumble then threw one body into the other
- `shootout` close-up now picks someone upright, not reeling, with a drawn firearm fired within 0.6 s
- `Interactions` focus: when the ray hits a downed or ragdolled actor and the player is looking at a loose `GroundItem` within 1.8 m of it, the item takes focus
- Checks: `emsWitness` and `familyWord` added to the stress set; A29 phone updated to the new rules; `SHOOTOUT_TRACE=1` prints a per-fighter timeline every 3 s in `shootout`
- Added crew and scene state to the EMS triage diagnostic and fatigue to the gait diagnostic
- The EMS staging line ("Shots near the patient. Hold back.") is now marked as said only once it is actually spoken. A dispatch line still on screen had been swallowing it
- Investigation tasks can now have their own location, saved with the task. When "Inspect evidence" finds a bloody footprint trail, the case gets a "Follow the trail" task at the trail's end. The officer reports the single resident in sight within 16 m wearing the trail's soles (0.5 confidence, Suspected) and leaves it alone when two match. Not yet verified: in the latest Murder Case run the killer left no prints (`Leads.wearer`, `Enforcement.Task.x/z`)
- Added officerLights to all020. It checks that night patrol carries the gun with its light on instead of a torch, that someone 8 m down the beam is lit by it, and that an idle officer walks to a loose pistol and puts it in evidence. Takes four night review shots
- Open: the weapon light's stealth cone does not light a person in front of it yet (0.05 measured, 0.6 needed)
- Open: murderCase fails after the report. The investigation runs every task and closes dormant with nobody named, because nothing tied an NPC killer to the scene. The killer's walk over the body has to be made to leave prints before the trail step can be judged
- Latest results: unit tests 78 run, 0 failed. fix51 48/49, talk53 53/58, talk54 44/46, talk55 12/16 (EMS judgement 6/6), talk56 8/13. The remaining failures are the Murder Case, the beam light and the takedown wrist pops

- Added the SKALETECH loading screen (`rpg.ui.LoadingScreen`, engine `astratto.skaletech.Reel` and `Beat`). It deals 10 backgrounds and 10 figures from shuffled decks with no repeats, holds each slide 6 to 8 s and alternates figure sides. Cuts are FADE, FLASH or HOLD, staged as a back crossfade, then the old figure out, then the new one in. The title, PARADISO and the tip are warped onto each background's panel through measured corners (`tools/skaletech-sync.py` fits them and writes `reel.json`). Pictures decode off-thread: upload 8 ms, 0.3 ms a frame
- Added `dark.combat.FightStyle` with per-profile levers in `darkproject.json` "fightStyles" (swat, military, patrol, family, street, citizen): spread, cover, flank, flee and suppress. NPC spread scales with it, untrained shooters worsen as they're hurt, squads hand failed flankers SUPPORT, covering fire and cover plans are rolled per 4 s bucket, and the flee lever ends fights with a line by role
- `AiSystem.crewmateInView` retargets an officer whose target dropped out of sight to an armed, visible crewmate of that target. `Brain.search` holds a breach when the hunt target is known
- Gave every gun its own recording: 10 guns repointed to new CC0 sources (27 guns, 27 sources). Added `everyGunHasItsOwnRecording` and `everySurfaceHasStrikeRecordings`
- Added `tools/impact-bake.py`, which bakes 8 takes each for concrete, metal, wood, glass, dirt, soft, flesh and water from a crack layer over a material layer, then levels every bank to its median body with a soft-knee limiter at 0.89 (`--level` re-levels without the source packs)
- Added `tools/audio-stress.py`. It checks every catalogue gun has its own mix, no two guns share a spectral shape, class weight, auto-fire separation at the real cyclic rate, per-bank take evenness and clipping, and that surfaces differ. Current result: 0 failures
- Automatic fire chokes the shooter's previous report with a 25 ms fade (`Sfx.voiceOf` and `Sfx.cut`), so a burst reads as separate cracks over one room tail
- Trimmed the drum MG recordings to their first report (each held a second shot 140 ms in)
- Added `astratto.fx.Strikes`: per-surface strike recipes (stamps, directional sprays, sparks, shatter). Firearms lays them through layered `Gore.Mark`s with a kind, alpha and life, and `Fx.spray` throws cone debris
- Added DecalAtlas kinds SPALL, SPLINTER, GLASS_WEB and GLOW (KINDS 21), and repainted BULLET as a jagged core with a bevel lit from below and shadowed above
- Merged the two pane systems: a fresh pane stops a light round and webs; a webbed pane, or a heavy round, goes through and comes down as physical shards (`Glass.shatter`) with a falling sheet of glitter
- Added `astratto.fx.LightPulses`: muzzle flashes and steel sparks are point lights that peak in a tenth of their life and cool from white-hot to orange. Reach is set by gun class, a suppressor cuts it to 18 %, and the brightest pulse near the camera casts shadows. Replaced the single `Firearms.flash*` light
- Added `dark.ai.Onlookers`: residents gather in a ring 7.5 to 11 m from EMS scenes, restraints and live investigations, some filming, with lines about what is in front of them. Rain, the small hours, temperament and their own wounds thin the crowd, and an unsuppressed shot within 40 m scatters it for 45 s
- Added `astratto.skaletech.Ending`, a timeline for ending cards (scheme plus timing; HEART and WIGWAG pulses). The death card is red with a slowing heartbeat at the edges and DEAD arriving as a split ghost; the new arrest card is blue under a light bar's wig-wag, with ARRESTED and the arresting officer. A single glint crosses each title as it settles. The band, edge soak and side lights are drawn as nested layers (no seams), and the subtitle is 22 px with a shadow The arrest card runs on real time across booking and plays the death sting
- Residents no longer lose health from their own cigarettes; only the player pays for a drag
- Added checks: `gunfireSurfaces`, `gunfireArmory` (all 27 guns: own bank, a light per round, marks, chokes), `goreShowcase`, `onlookersQa`, `endingScreens` and `EndingCardTest`. `smokersLive` now requires no health lost
- Fixed AE-00971: the drum MG played two gunshots per round
- Fixed AE-00972: residents smoked themselves down to half health
- Fixed AE-00973: the old pane path shattered every window on the first round, so the web rule never ran
- Fixed AE-00974: strike stamps were sized by quad, not by painted content, so a pistol crater was about 9 mm wide and could not be seen. `Strikes` now sizes from the crater (about 10 cm) with a soot layer under stone, steel and wood
- Fixed AE-00975: `Decals.add` mapped the picture bottom-up on walls, inverting crater shading
- `Decals.add` clips wall marks to the face that holds them (`room`). A glass web always stops at its own pane
- Fixed AE-00976: `Enforcement` ran a murder's scene tasks without ever opening a `Homicide` case, so city killings had no detective, canvass, bloodied suspects or verdict. Finishing "Assess the scene" opens the case; eyewitness answers and the verdict go back through `reportWith`; the report is held up to `homicide.canvassWait` (300 s) for the canvass
- Added `Homicide.look`: the detective weighs what shows on each person asked (unexplained blood, matching soles, a fresh wound when the killer bled, a fitting weapon in hand). One sign alone stays under the charge threshold
- `Homicide.armsFit` no longer reads inventories, only a drawn weapon
- Fixed AE-00977: a scene task whose officer had drifted off swapped officers every 30 s without sending anyone. They now get a SCENE duty to walk back, and the report is written wherever the officer is
- Fixed AE-00978: a lost arm's blood was painted on the missing arm and the wound cap lay flat on the swinging joint. `Gore.soak` stains the clothes beside the stump, and `Gfx.stump` draws a torn stub with meat at its end
- Added exit wound stains on the far side for hard hits from range. Arterial spurts leave sideways from a lost arm or leg
- Fixed `Onlookers.hold` treating `Brain.travel` (true on arrival) as success or failure, which dropped every watcher on their first step. Fistfights are now a spectacle; an armed fight is not
- Checks: goreShowcase holds its subject by stilling the AI (custody dresses wounds, so nothing bled) and shoots at the skin, not the spine; QA pictures use `reviewCam`
- Added `dark.ai.Habits`: STRETCH, WRIST, NECK, YAWN and LOOKOUT for residents standing idle, picked from the hour, sky, injuries, trait and incidents within 40 m. `Npc.Reply` gained LAUGH, POINT, CLAP, ARGUE and WHISPER with their own lengths. `Rig` poses trunk, head and hands for both, and `Social.face` gives each gesture a face
- Added `dark.ai.Motives`: per-resident fear, startle and residual stress. Fear follows the five impact curves by distance (a lower curve for fighters and hard temperaments), one source counts once per 6 s, and each channel has its own decay and quiet delay
- `Stealth.hear` passes gunshots that reach a resident's ears to `Motives.gunfire`, which picks run, look or carry on from fear, temperament and work. `Alarm.react` feeds scenes in as well
- `Brain` keeps people hidden until fear drops under 0.20 for two seconds (45 s at most, 14 s before). `Habits` reads leftover stress: they keep looking over their shoulder
- Added MotivesTest (curve values, range limit, ordering) and gunfireNerves
- Added `dark.ai.PersonalSpace`: standing within 1.2 m of a resident for more than 2 s builds irritation at .08/s, scaled by temperament and regard. Stages at .25, .50 and .75: they shuffle away, warn, then leave. Hard temperaments the player has also angered fight instead. Greetings lower it, insults raise it
- Added PersonalSpaceTest and the personalSpace check
- Added `dark.ai.Wary`: directed suspicion, directed grievance and curiosity
  - Suspicion: +.15 per sighting, at most once per 8 s for each cause (following, crouching in view, unexplained blood). Fades .01/s after 25 quiet seconds. Look at .15, ask or leave at .30, tell an officer within 30 m and in sight at .45
  - Grievance: +.30 for each remembered crime against the resident or someone they regard at .45 or higher. Fades .004/s after 120 s, or .003/s after 180 s for the player. The resident confronts, avoids or comments on seeing them in custody
  - Curiosity: first soldier, SWAT officer, police dog or ambulance crew seen each day
  - New checks: `strangers`, `WaryTest`
- Added `dark.ai.Drives`: recreation drive (+.05 per world hour, -.35 for a finished activity) picks leisure spots with social drive, residual stress, who is there and distance. It replaces the fixed daily rota in `CityLife.leisure`
- `Motives.feel` marks where a serious fright happened. Residents avoid leisure spots within 45 m of it for 10 minutes, and those with stress of .15 or more go home
- Added DrivesTest and the spareTime check
- `Apprehension.seek` deploys a K9 team when the area search for a serious resident suspect starts. `dogFound` updates the last known position, `dogHas` moves the case to SURRENDER, and the handler leaves the search while on the lead
- `K9` keeps scent trails for residents with an open case or an unresolved incident from the last hour; trails expire after 15 minutes
- Added `Brain.beastCry` for lines about dogs and other animals, and the dogTracksKiller check
- `Onlookers` treats burning buildings and trees as a spectacle, one per 14 m, with the crowd held at least 13 m back. People whose nerves say run no longer join any crowd
- `Brain`'s FIRE_RESPONSE goes through `Motives.fire`, and `Motives.alight` makes a burning person frighten whoever sees them. `Motives` remembers what scared someone, so hiding lines fit a gun, a fire or a person
- `Gfx.blazes` puts flames on the exposed faces of burning blocks. They were emitted inside the solid block, where walls hid them. A building fire now has one smoke column, embers and a light, all scaled to its size
- Added the fireCrowd check
- Rewrote `Rumors.line`: gossip, news and witness accounts are built from what happened, how the teller knows and who they are, with several phrasings each. `Dialogue.smallTalk` and the spoken crime report in `Law` share it through `Rumors.deed`
- `AiSystem.say` drops a line someone within 22 m said in the last 25 s (6 s for police and medics). Whoever the player is talking to is exempt
- Burning people carry three fires that grow over the first seconds instead of one small flame
- On-duty medics no longer join crowds of onlookers
- Added the aftermath check: a street shooting followed until medics, police and residents are done with it
- Loading a save clears fear, irritation, crowds and dropped-gun memories
- Flankers waiting for covering fire shoot for about a second if they can see the target, then go. Two could stand waiting on each other
- Added checks habitStreet (a minute of unprompted habits), habitSheet (30 pictures, three per animation) and shootoutNight
- Fixed AE-00979: the cover-first rule only reset on arrival (`coverAt`), so an officer who never reached cover planned cover again forever, and `CombatTactics.move` returns before the firing code. `settle` counts a failed run as a try, movers run instead of walk, and `Brain.onTheMove` fires on the way with a wider spread
- Fixed AE-00980: added `AiSystem.backUp`. A fighter with a crewmate in a live gunfight within 35 m takes the shooter if in sight, or gets a `Hunt` (flag `backup`) to where that crewmate last placed them. Added situational lines for it
- Fixed AE-00981: `Apprehension.fight` gave the suspect the lead officer as a target at any distance. It now needs an officer they can see within 45 m
- Fixed AE-00982: `PoliceArms.readyMember` holstered as soon as the target was disarmed. A gun fired in the last 15 s stays out
- Fixed AE-00983: only the police checked their line of fire for their own side. A Family shooter now holds fire while a crewmate is in the line (`Firearms`, `Brain.blocker`), and `armedThreat` no longer counts crewmates
- Fixed AE-00984: `Leads.examine` dropped footprints made before the incident was reported. The trail now counts from when the victim bled, so "Follow the trail" runs
- Fixed AE-00985: the street census could unload a killer standing by the body. `Population.involvement` now holds anyone on a detective's list and anyone bloodstained within canvass range of a killing
- Fixed AE-00986: an officer searching with no target (`Hunt.target` 0) counted as busy. `Enforcement.fitForScene` now lets a killing interrupt that search
- Fixed AE-00987: each body at one address took its own patrol officer. `Enforcement.covered` staffs one investigator per scene (`enforcement.sameScene`, 25 m) and works the rest in turn
- Fixed AE-00988: filing the scene report cleared every suspect below CONFIRMED, including the one the detective had just named. `Enforcement.charged` keeps that link, so the arrest goes ahead
- Fixed AE-00989: `PoliceArms.ready` returned early when the gun was already equipped but holstered, and swapped to the nightstick when the target was lost for a moment. Officers now draw at once and keep the gun out while shots are still being fired nearby
- Fixed AE-00990: armed civilians and Family members fired through passers-by. They now hold fire if anyone is between them and the target, except hotheads and gunmen on a rampage
- Fixed AE-00991: a gun knocked more than 1.2 m away in a fall was forgotten. `Npc.lostGun` keeps it for 12 s and `Brain.scramble` goes back for it within 7 m, unless the target is standing over it
- Fixed AE-00992: `Fx` drew blood drops, splats and mist at full brightness in the dark. They now take the light of the place they're in
- Fixed AE-01004: a restrained or arrested person still counted as an armed threat, so `Firearms.inDanger` ignored them and officers fired through the people they had just cuffed
- Fixed AE-01013: `Apprehension.go` issued officer duties for 1e6 s and only cleared them for officers still on the case, so one who left the case kept the duty. Duties now last 10 s and the open case renews them
- Fixed AE-01012: `Enforcement.clearBystanders` gave medics on a call a `MOVE_ASIDE` duty, which `Ems.follow` won't replace, so a partner stood outside the cordon for up to 30 s. Crews on a scene are now skipped
- Fixed AE-01011: a medic already talking dropped the line confirming a death. `Remains` now ends the current line first
- Fixed AE-01010: `AiSystem.discard` left a knocked-down NPC in `Reactions`, which stood them up after removal and moved their dropped weapon into the removed actor. `discard` now cancels the reaction and releases the ragdoll
- Fixed AE-01009: `Remains.remove` recorded a worn bag as destroyed but not its contents, so the item ledger drifted. New `WorldState.burnWhole`
- `Firearms.fire`: non-police shooters also hold for a bystander up to 5 m behind the target; aggressive ones do so about half the time
- `Npc.coveringAt` records covering fire. `LEAK_WATCH` names the last holder of a missing item (`Invariants.places`)
- `shootout` counts strays per shot instead of per pellet, credits a stumble to a heavy hit within the last second, and removes Family reinforcements afterwards
- Fixed AE-01008: `CombatTactics.move` only counted near misses as being under fire, so an armed NPC who was hit stayed in the open. A hit in the last 4 s now counts, whoever fired it, and anyone under 65% health always looks for cover. Applies to every armed NPC through the `cover` lever, not just police and soldiers
- `CombatTactics.cover` searches out to 11 m when there is nothing within 7 m
- `Ems.work` leaves a body for a living patient only when the clinic has a trauma kit; without one the crew swapped between the two calls forever
- `AiSystem` shared-line window raised to 75 s within 30 m (12 s for work calls). More lines for police finishing a search and for people who find blood
- New check `emsSameScene`; `emsTriage` places a witness at each scene; `murderCase` and `aftermath` run first in `allStress`; `SHOOTOUT_TRACE` also prints each tactic decision
- Fixed AE-01007: every member of a gun squad could roll out of flanking after the leader ordered it. `Squads.order` now sends the most willing fit member when a squad of four or more has no flanker
- `Motives.muttered` skips lines used by anyone hiding in the last 75 s
- Fixed AE-01006: `Ems.work` dropped a living patient whenever the lead was assigned a body at the same scene. The crew now leaves the body unless it is already being bagged or carried
- Fixed AE-01005: `Onlookers` kept the position a spectacle had when the crowd arrived, so a suspect being walked away passed straight through it. The ring now follows and backs off
- Fixed AE-01001: every body at a scene restarted each officer's 60 s search and repeated the all-units call. `Gore` now records where an officer has searched (25 m, 10 min) and where every unit was already called (25 m, 3 min); later bodies get their own lines
- Fixed AE-01002: an NPC officer whose target had just died or gone skipped the line-of-fire check, and `armedThreat` could count an officer from another town as a threat. `Firearms.inDanger` now works without a target
- Fixed AE-01003: `Onlookers.spot` only kept clear of the spectacle being watched, so the ring round one could land on another
- `Firearms.hitLog` entries now carry the shooter's target, time, distance and threat flags
- Fixed AE-00999: the hold-fire check used the aimed spread even when the shooter was firing from the hip or rattled, so the real round could land outside the cone it cleared. `Firearms.cone` now gives both the check and the shot the same spread
- Fixed AE-01000: ambulance crews used frightened-bystander lines (`Motives.hiding`, `Motives.say`, `Gore` cries); crews on shift now have their own
- Fixed AE-00998: officers only checked 15 m behind a target, so misses hit people further down the street. `Firearms.inDanger` now checks up to 70 m, limited by the gun's range, across the full spread
- Fixed AE-00996: spoken crime reports printed the internal crime name, such as "armed_assault"
- Fixed AE-00997: a survivor could say that someone had killed them, and unsolved killings were blamed on "nobody"
- Fixed AE-00995: a killer who was a passing visitor despawned once past the canvass radius, so the case could never be solved. `Population.involvement` keeps them in play for a day
- Fixed AE-00994: Family members could shoot a crewmate stood just behind their target. The hold-fire check now runs 5 m past the target for crewmates
- Fixed AE-00993: people hiding or hurt by a fire used gunfire lines such as "Someone's shooting!"
- Narrowed `Brain.blocker` from 0.75 m to 0.5 m (0.65 m past 10 m). Crews stood side by side kept stepping aside instead of firing
- Lowered the tint of fresh blood pools from 1.0 to 0.62, drying to 0.38
- Detectives no longer canvass officers who worked the same scene. Bloodstained people questioned about a killing have their own answers
- Verified in game: murderCase passes start to finish (named at 127 s, in custody at 130 s) and swatRaid passed five runs in a row
- Changed swatRaid to build its compound on the emptiest lot it can find (`openLot`), with the player close enough for the ground to load. The old spot was partly built over, so most officers had no route to a door. The lot is put back afterwards
- Changed `Brain.searchBark`: lines depend on being indoors, having company and how cold the trail is. Removed "Come out, come out..." and "Gone to ground, it seems."
- `Gore.ownWork` and the body-found cry no longer interrupt somebody who fired in the last 30 s
- Verified in game: gunfireArmory (27 guns, 90 rounds, own report, light and marks each), gunfireSurfaces, smokersLive, goreShowcase, onlookersQa
- Added `dark.law.Raids`, a search warrant served on any box of the map: STACK, KNOCK, ENTRY, SEARCH, DONE. Tactical clears roofed spots it can see, patrol holds the corners, suspects dump drugs, fight, run or surrender, and two officers move drugs and guns to evidence. Nothing in normal play serves a warrant yet
- Added `demoniosRaid`, `kinfolkRaid` and `quietRaid`: ten gang members against five SWAT and five patrol officers. In the first two the yard opens fire before the knock, in the third everyone is indoors
- Added `GangStyle` and `GangTalk` (`gangtalk.txt`) for the Kinfolk and Los Demonios. Ranks are Chequeo, Homeboy, Palabrero, Ranflero and Corona, and BG, YG, Shotcaller, General and OG. Generated members are spread over the lowest three, and the stored rank matches the title
- Fixed AE-01014: `PoliceArms.lethal` counted every armed member of a crew as a threat while one of them had fired. `harmless` excludes anyone empty-handed who has surrendered, is restrained or is fleeing, and `Firearms.fire` checks it again at the trigger
- Fixed AE-01015: the body-found cry in `Gore` now skips anyone restrained, in custody or in a crew. They have their own lines and file no report
- Raid searches skip the bodies of police and soldiers
- Added `WindowEscape`: a frightened resident with the nerve for it breaks a window and goes through by way of `Traversal.through`
- Added `Moment`, situational openers used by `Social.greet`, and the `talkToEveryone` check
- Rewrote `rpg.render.Faces` as 21 poses of 21 values each (neutral and 20 moods) with their own blend speeds, used in the world and in portraits. Added the console command `face <mood> [seconds]` and the `twentyFaces` check
- Rewrote the Sydney death fall: one knee gives first, head shots cut all muscle at once, body shots hold briefly, bleed-out sinks, and nothing stiffens once the body has tipped
- Fixed AE-01018: added push-out caps to Impulsis (`maxPush`, `maxTurn`), set for ragdolls only. No body was thrown in 160 lab deaths over 10 scenarios. 8 of them had not settled within 15 s
- Fixed AE-01017 and AE-01016: zero-impulse deaths no longer apply the default shove, and a missing leg blocks standing up
- Added `Gore.chunks`, up to 48 rigid pieces from a destroyed part that stain where they land and last 150 s. Fatal wounds now size their bleeding from the round's force instead of the health that was left
- Fixed AE-01020: `Rig` eases the hand and elbow through every change of grip, keeps the hand's speed and bends the elbow from where it was. `Actor.lift` ignores a second pickup of the same item
- Climbing feet now follow a damped spring, and the knees lead over a sill
- Added the `weaponMotion`, `windowEscape` and `bodiesFall` checks
- Verified in game: demoniosRaid and kinfolkRaid passed 34 of 34 in one run
- Known issues: windows still show a knee snap and a foot passing through the sill in the motion report

### Facing
- Added `rpg.world.Facing`, one self-contained file that decides which way a placed object points. `front` reads the model: it draws the front and back flat, compares the detail on each and adds the lean of a backrest or bracket. `solve` tries each quarter turn against the room (solid behind, open in front, turned to an owner) and uses the typed facing only to break ties. Long pieces only turn end for end
- Added `dark.world.Placing`, which runs every map piece and every piece of player-bought furniture through it. Chairs and armchairs look at the nearest table, desk or counter, desks at their chair and tills at their clerk. Each correction prints a `[Facing]` line
- Measured every indoor furniture kind: each has its front on -z or is the same both ways round
- Fixed AE-01021: map pieces against east and west walls were typed a half turn out (wardrobes, lockers, bookcases, bedside tables, paintings, mirrors and gun racks). Some chairs had their backs to their table, and the cremation retort had its loading door against the wall
- Added `FacingTest` and the `facings` check, which fails if any piece in town stands the wrong way round

### Smart objects
- Added `dark.smart.SmartObjects`: the hands go to the object, its doors open and then the screen opens, because the world pauses behind a screen. Closing puts the hands back and shuts the doors
- Added `Actor.Use` (DOORS, SINGLE, SHELF, RUMMAGE, LEAN, TYPE, WASH, CURL, PRESS, DIAL, CARD) with poses in `Rig`, and hinged `Leaf` doors, state and display slots on `Furniture`
- Added `SmartModels` and furniture kinds SAFE, JEWEL_CASE, VENDING, JUKEBOX, DUMBBELLS and FLOOR_LAMP. The fridge and sink use the interior models. `SmartFixtures` places 19 pieces against real walls clear of doors and standing spots, plus the jeweler's counter case
- Safe: cash held in a ledger account per unit (`safe:<unit>`) and counted in net worth, plus item storage. Fridge: food only, through the new `Inventory.only` filter. Vending: three machines stocked as unstaffed stores (`Store.machine`). Jukebox: lights and music that fade with distance; one track so far. Floor lamp, sink and dumbbells have no screen
- Jewelry case: contents follow the shop's stock. The glass has to be broken before anything can be taken by hand
- Added the jeweler Fool's Fortune, its clerk Inez Calder, its store, its account and its security building
- Beds open `BedScreen` (hours, wake time, rest), and the player gets in and lies down before time passes. Added `SafeScreen`, `VendingScreen` and `JewelryScreen`
- Wardrobes, storage lockers, gun lockers, ATMs, alarm panels and footage computers now have a reach animation. Lockers and wardrobes have opening doors. Cameras, recorders and panels show their state in lights, and retail shelves show how much stock is left
- Storage lockers are two cells tall, and unit lockers are no longer drawn as chests
- Added the `smartHands`, `smartGoods` and `smashAndGrab` checks

### Bank and payment
- Checking and Savings are opened in person at a teller: a $50 fee for Checking, then a $500 transfer for Savings. Removed balance caps, the rental unlock and the automatic Savings unlock. Added the bank counter and its screen (`CounterScreen`)
- `Money.routeFor`: under $1,000 pays with Cash or Checking, Cash first, and Checking when cash is short. $1,000 and over is Checking only. `nextPay` toggles between them
- Death and arrest fees the player can't cover are kept as debt instead of being dropped
- The calendar epoch is Sunday, June 3, 2007 for every new profile
- Added the `banking` check and extended `WeeklySystemTest`

### Wanted levels
- Rewrote the star ladder from the GDD table: one star for assault, public gunfire, pointing a gun at an officer, trespass or basic theft; two for assaulting an officer, an explosion or a store robbery; three for a dead officer, several dead civilians, a shootout or a bank robbery; four for several dead officers, five dead civilians or stealing from the military base. Five and six each need a new act as serious as a four star one, or an explosion
- Fixed AE-01022: a single civilian shooting went straight to four stars
- Fixed AE-01023: robbery wasn't on the list of crimes witnesses report
- Fixed AE-01024: stars could only fall during a search. A tier that rises mid search now also extends `searchUntil`; it kept the first tier's timer and ran out early
- Public gunfire and explosions are offences of their own
- Added `Roadblocks`: from three stars an officer goes to a nearby road and sets out barriers, with more at higher tiers and no gaps at five. They are removed afterwards
- Police dogs now wait for three stars, and sheriff's units have orders during a live chase
- Fines and sentences matched to the GDD: criminal mischief $150, trespass $100, threats $300, aggravated assault $750 and 6 min, obstruction one star with $200 and 3 min, robbery $900, public gunfire $250, explosives $900
- Fixed AE-01051: a victim's death opens its own case, and nothing joined it to the shooting already on file. `Enforcement.tally` puts a body police can see, or one that has been called in, on the live suspect if they shot that victim or were violent within 70 m and 20 minutes. Officers nearby comment on it
- Fixed AE-01052: `Enforcement.followShots` sends officers on scene, cordon or response duty to gunfire within 65 m and moves a running search to the newest shots. Raid teams are excluded. `Firearms.gunfire` now records the shooter, and shots that hit furniture count
- Fixed AE-01053: `Brain.fearFor` skips killers who are in custody or on the ground
- Fixed AE-01054: during a raid, `Apprehension.downed` hands a wounded suspect from SWAT to a patrol officer on the cordon
- Fixed AE-01055: an ambush holds position and fires for 2.6 s after it springs before anyone takes a new post
- Fixed AE-01056: `Breaches.square` moves the breacher exactly in front of the door during the wind-up, up to 0.95 m
- Fixed AE-01057: `Firearms.fire` now needs an NPC's gun to be in hand
- Fixed AE-01059: `Holdup.stir` frightens everyone who can see or hear the holdup, staggered, and one of them calls it out
- Fixed AE-01060: `AiSystem` no longer turns someone mid-`Entry` toward their walking direction
- Fixed AE-01062: `Enforcement.worksHere` skips obstruction while a legitimate task's waypoint is inside the perimeter
- Fixed AE-01064: `Enforcement.stackSpot` places the stack along the outside wall. The old spots were inside the wall, so each team waited out the 40 s timeout
- `breachDoctrine` checks that the stack is reached and that SWAT is inside within 75 s
- Fixed AE-01063: the diving officer's `proneYaw` blends to their own yaw before the tilt ends
- Fixed AE-01061: guardians use `combatGoal` straight to the boss's side when the way is clear instead of replanning
- The ram swing drives the hips and arms forward, and foot planting in `Rig` eases in with speed
- `Rumors.deed` says "held them up", and small talk has seven more replies
- Fixed AE-01058: a boss only runs while every guardian within 18 m is less than 5 m away
- `CityChecks` helpers read `Hud.open()`, so `talk` and `pick` work with spoken conversations
- Added the `starLadder`, `playerRampage` and `berserkRampage` checks

### Store robbery
- A clerk held up at a working register goes to it, opens it, lifts the cash out by the bundle and holds it out. A frightened clerk cries first and works slower. The money goes back if the robber leaves, holsters or can't carry it
- Fixed AE-01025: each bundle taken from a till at gunpoint opened its own petty theft case. It is one robbery now
- Added the `clerkTill` and `loudRobbery` checks

### SWAT, police and gang animation
- Breaches are acted out: four bangs on the door, a crouched stack with a hand on the next shoulder, then a ram carried on the back, a shotgun to the lock or a soldier's charge. The door gives on contact and the breacher clears the doorway
- Fixed AE-01026: officers drew their guns again halfway through a ram or charge
- Added 12 police idles chosen by what the officer is doing, also used on posted duty. Police and gang members without a daily routine are no longer skipped by `Habits`
- The Family, Los Demonios and the Kinfolk each have their own stance, walk, run, pistol aim and idles, and their own way of facing rivals and mourning
- Raids reach the rest of the city: onlookers, gossip, a wary gang, a day of higher prices from dealers short of the seized drug, and police talk. Raids are still only started by checks
- Added the `breachMoves`, `copMoves` and `gangMoves` checks

### Night and lighting
- Warmed the street lamps, kept more colour at night and lifted the darkest skin tones and undersides
- Fixed AE-01027: the light haze drew a dotted mesh over the night sky (`fog_apply.frag`)
- Fixed AE-01028: rain made puddles on indoor floors (`world_gbuffer.frag`)
- Fixed AE-01029: gun lights didn't light open streets or people
- Fixed AE-01030: gun smoke was drawn at full brightness in the dark. Smoke and dust now take the light around them
- Eyebrows, creases and mouths now have contrast on dark skin
- Added the `nightScenes` pictures

### Interface text
- Cut every interaction prompt to a word or two (Bank, Shop, Open, Steal, Change, Talk, Frisk, Treat me). "Pocket Cash" is now Cash on every screen, and payment choices read Cash and Checking

### Documents
- Added `clothing.txt`, a list of every garment on sale with its price and look
- Updated the GDD for the start date, gang colours and ranks
- Merged the two 0.0.2.0 sections and renamed the update

### Test status
- `smartGoods`, `smartHands`, `smashAndGrab` and `banking`: 116 of 119. The wardrobe check now accepts the home menu, and the jeweler's wall case that had no room was dropped. The three smart object checks had no failures in the rerun
- `facings`: the first run turned 65 map pieces and found more from two other placers, about 240 pieces, plus false alarms on symmetrical ones. Both are fixed in the source and compile. The check and `FacingTest` have not been run since
- Known issue: `clerkTill` still fails. `Services.minding` does not count the clerk as staffing the register, so the till stays shut and no cash is handed over
- `starLadder` passes with the longer search timer
- `clerkTill`, `loudRobbery`, `breachMoves` and `gangMoves` had failures in their last full run (57 of 79 overall; `copMoves` passed). The `loudRobbery` check has changed since and is not verified
- `playerRampage` and `berserkRampage` have not been run. Both raids need a rerun with the city reactions in
- No picture set has reached 9/10 yet
- Rewrote the firearm branch of `Rig`: staggered stance, recoil through hips, trunk and shoulders, head weld for long guns only, elbows held below the wrist. `along` runs draws and holsters on one Hermite key path, reversed for holstering, with hip, waistband and jacket origins by gait style
- Added `Rig.State.gunKneel`, a one-knee pose for a stationary crouch with a gun out
- `HeldRigTest` now checks head roll, muzzle line, elbow height, reach, foot stagger and the support hand, and limits any joint to 3.2 px a frame during a draw or holster in every style. `weaponMotion` passes for police, SWAT, Demonios and Kinfolk
- Fixed AE-01037: `PoliceArms.collectWeapon` took a gun the frame it was dropped. It now waits 1.4 s from release
- Fixed AE-01038: the hold-up duty used the default 1.2 m arrival radius while `Holdup.atTill` waits for 0.55 m, so the clerk timed out into the pocket branch. The duty now arrives within 0.4 m. `clerkTill` passes for a full handover and for a robber who backs out
- Raid compound cover used `Blocks.CRATE`, an object cell that is never drawn. It now uses planks
- Added `rpg.ai.SquadPlan` (pure logic, `SquadPlanTest`) with nine plays and ten posts. PROTECT, HOLDOUT, AMBUSH and MANHUNT are new. Posts are scored on health, armor, weapon, flank and suppress levers and distance, with a 0.35 bonus for keeping the current post. Precision rifles and machine guns never take POINT, FLANKER or CUTOFF
- Rewrote `Squads` around one shared plan per crew per fight. Targets of the same crew within 32 m count as one fight, the plan keeps its mark while a member still sees them, and members on a backup hunt are included
- `CombatTactics` runs each post, including blind suppressive fire on a last known position (never police), field first aid that stops the bleed-out clock and guards who stand off the attacker nearest the principal
- An ambush counts as noticed when the target engages, hunts or sees a member within 14 m (10 m sneaking). It springs at 9 m, on a shot or after 16 s
- `Gfx` records the drawn barrel end in `Actor.muzzle`. `Firearms` places the flash there and `Fx.shotBloom` uses the shader's muzzle flash kind instead of smoke
- Fixed AE-01040: `Brain.onTheMove` fired without raising `cs.aim`. It now waits for 0.85
- `Squads.busy` holds back rumors, scene discovery and remarks over bodies until six seconds after a member's last squad order
- Added the `squadDetail`, `squadHoldout`, `squadAmbush`, `squadManhunt` and `squadWar` checks. Set `SQUAD_TRACE=1` for a trace once per second
- Added `game/tools/quick`: `compile.sh` (changed files), `test.sh` (unit tests), `poses.sh` (offline pose strips) and `city.sh` (checks without Gradle)
- Run legs now keep a 0.9 px soft limit at full stretch. The limit used to fade out with speed. Peak knee acceleration when breaking into a run drops from 885 to 643 m/s2. The 1,344 m/s2 reported by `gaits` came from `shot()` redrawing the figure mid-measurement, so pictures are now taken afterwards. `GaitRigTest` holds every gait style below 650 m/s2 from a standing start to 8.2 m/s
- Extended `FixtureActivity` with resident-only uses for vending machines, jukeboxes, dumbbells and ATMs. Purchases go through `Stores.npcBuy` and withdrawals through `Money.withdraw`. Added the `smartTown` check
- `AiSystem.crewmateInView` no longer lets police or soldiers pick a crew member who is neither fighting nor has fired in the last 15 s
- `Breaches.blockingDoor` keeps a stack member on their door when a route recheck comes back empty. Anyone stuck short of their stack spot for 4 s now counts as stacked. `Brain` no longer runs `askAround` for SWAT, busy squads or a search line
- Ammunition is keyed by `GunClass` through `Guns.rounds`. Added SMG, small rifle, tactical rifle, sniper rifle and machine gun rounds. `rifle_ammo` is now assault rifle only and `pistol_ammo` no longer feeds SMGs. Existing IDs are unchanged, so carried boxes survive in older saves. Added `AmmoTest`
- `Money.official` settles fines from Checking whatever the amount. `CityLaw.payFine` uses it
- Property data follows the GDD: rent and leases run on a seven-day cycle, `unit_d` rents for $300, the shop lease is $700 and the five bill classes total $45, $85, $175, $220 and $400
- Vault legs hold the feet at least 6.2 px ahead of the hips. They used to pass through the hip joint, which left the knee direction undefined and snapped it at 2,382 m/s2. The peak is now 447. Added `VaultRigTest`
- Added `dark.smart.Paying`, fed by `Money.paid` and `Money.drew`: cash handover with the register, a card use, and `Actor.Use.COUNT` after a withdrawal. The player's gesture waits for the screen to close. `CityLife.browsing` sends shoppers to a shelf first. Added the `smartPaying` check
- `CityAcceptance.shot` draws with almost no time step while joints are being measured, so pictures no longer read as snapped joints
- `Breaches`: a breacher still more than 0.5 m short after 3.5 s hands the job to the closest team member. When one door goes, other teams within 45 m finish their own for 9 s instead of rerouting. `Raids` now calls `rattle` when a raid is blown
- `LOCKPICKING` now follows GDD O11 Burglary: tier 2, $400, 3 min
- Added `light.roomDay` and `light.roomLamp`, extra bounced light for roofed rooms, and the `roomLight` comparison check
- Rebuilt `Props.bedding` as a seeded quilt (five cloth sets, three patterns) with hems, sheet creases and a dented pillow. Added `tools/quick/props.sh`, which draws prop boxes offline
- Shortened the home menu labels. The jeweler now has a talk choice and a KLASP Shop action

### Brickle phone
- Added `Phone.Model.BRICKLE`, a clamshell at $100, and made it the starter from `grantStarter`. Existing saves keep the phones they have. The Pane, Aurora and Kore are still sold
- Added `dark.ui.Brickle`: a lid and base on a hinge drawn from four render targets, a 176 x 220 display, an outer screen with the clock, date, unread count or caller, and a 21-key keypad with a five-way ring. It covers home, menu, contacts, messages, map, town, camera, gallery, calls and settings
- The arrows and Enter drive it as before, and every key can be clicked. Number keys type on the idle screen, and 911 opens the emergency services
- Settings: three wallpapers, three ringtones, key tones, text size and brightness, saved per device
- Added `dark.phone.Tones`, which generates all its sounds: DTMF pairs, key clicks, the hinge, ringback, message alert and three ringtones. `Phone.tone` picks the ring and message sound for the active handset
- `Gfx.phoneProp` draws the open clamshell in the hand (`Actor.phoneFlip`)
- Added the `brickle` check, which pictures every screen

### Police dispatch
- Every garment in `clothing.json` now has appearance data (color, swatch, type, how it is seen, markings), with an `issued` list for uniforms and gang clothes. `Wardrobe` refuses to start if one is missing
- `Enforcement.Incident.seen` records skin, sex, build, hair and shoes when the crime happens. Witness, officer and camera reports copy it into the description, so a later haircut changes nothing. It is saved with the case
- Added `dark.law.Dispatch`. It reads out a report, new details, a name, a sighting, a lost suspect, a higher star, the all-clear and an arrest, only when a reported crime is linked to the player and only from what was reported. Phrases are in `dispatch.json`, dealt from shuffled decks. A call already used or over 340 characters is redrawn
- Added `Bulletin` to SKALETECH and `DispatchCard`, a typed card at the top left with radio blips and a figure dressed from the description. The needs tags move below it
- Moving the whole HUD to SKALETECH would issue the same draw calls, so only animated pieces use it
- Added the `dispatcher` check

### Compounds and factions
- Added `dark.role.Compounds` and `compounds.json`: 24 activities, 7 building types, staffing sizes and the 32 reserved sites from the GDD, with warehouse, clubhouse, back office and machine shop plans. A crew needs its own kind of activity, a fitting building, enough free members and real goods
- Compounds make batches with on-shift staff, raise the alarm, get raided by police or rivals and save their building, doors, crates and staff
- DevCity now has three: Yakuza at block 0,3, Los Demonios at 4,0 and the Kinfolk at 4,7. `Compounds.settleIn` opens them once per save. Staff go home off shift
- Added the Yakuza as `Roles.Role.YAKUZA`, with five ranks, a treasury, three garments, stance, walk, bow and tie-straightening idles, fight style and six residents. Los Demonios and the Kinfolk have four more residents each. `Role.feels` holds how the factions regard each other
- `gangtalk.txt` has a fourth column with a Yakuza version of all 569 lines, in clipped English with Japanese slang. `GangTalk` applies it. All Yakuza names are Japanese
- Added `compound` console commands and the compound raid checks
- `Compounds.guest` handles the player on a crew's property: two warnings, then a fight. A drawn gun, a hand in a crate in view, or an attack skips the warnings. Staff notice missing goods and people on the floor and search for 35 s. They stop chasing once the player is clear, and `barred` (saved) remembers an unmasked face
- Members of the four crews never talk to the police. `Roles.tight` is checked in `Law.report` and `Enforcement.reportWith`, and in emergency calls, tip-offs, interviews, detective questions, hold-up calls, complaints, damage reports and alarm panels. They say they saw nothing
- Added `dark.role.Contracts`, from GDD 4.9.10: grievances, reports up the chain of command, sanctions, private contracts, held money, a 72-hour limit, a 48-hour cooldown per target, a 24-hour grace period for new players and one optional first job. Residents and the four crews can target residents or the player. `Law.crime` feeds it, `Recovery` settles it, and everything is saved
- Contracts show in Opportunities, Missions, Duty and conversations. Added the `CONTRACT` offence, for deals a bystander overhears
- Players in a crew can no longer phone the police. Ambulances still work
- Added the `contracts`, `contractHit` and `contractYou` checks
- Added the `breakPushy`, `breakQuiet`, `breakLoud`, `breakPolice`, `breakNight` and `crewSilence` checks

### Raids and temperaments
- Added `dark.social.Ways` and `temperaments.json`. Each of the 19 temperaments has its own reaction time, breaking point, first move in a raid and spoken lines (190, none repeated)
- Added `dark.law.RaidNerve`. People inside a raided building decide from what they can hear and see: stand, dump the goods, save them, slip out, hide, guard, look, call for help, refuse or give up
- SWAT can hold, pull back when hit hard and refill the team. SWAT also searches when every patrol officer is busy. One search had waited 40 s
- Officers cut off a fleeing suspect, ask witnesses which way they went and give a suspect a chance to give up. Rival crews and defenders choose between pressing on and leaving
- `Breaches`: the knock now comes at 2.5 s instead of 31.8 s, and window entries stack properly
- `Rumors`: dead people no longer pass on news, people in a raid or defending a compound do not gossip, and the same news is not said twice within earshot
- `CombatTactics`: guards more than 7 m behind a retreating boss drop back with him and stay with him after losing sight of the shooters. The boss keeps leaving if his own goal changes
- `Brain.goTo`: a new destination clears the wait left by an unreachable old one, which could last 2 to 64 s. Guards keep a route that still leads to a moving boss

### Clothing and interface
- Clothing prices, restocking and resale follow the GDD. The waistcoat is $495 (was $1,150) and white tees $18 (was $25). Sold-out clothes and salon supplies now restock. Resale depends on what the garment cost, where all of them had a $10 base
- Added four starter garments
- `Ui2D` sounds every press and hover on the title, licence, settings, pause, shop and security screens, using existing sounds
- Fixed the fitting room view

### Animation
- Smoothed the ram swing, the breacher's step off after a shotgun breach (peak 1,534 to 493), hand reach to door handles and the hands during the crouch takedown

### Tools
- The game launchers share one lock, so two games cannot run at once, and it clears after a crash. `compile.sh` also compiles SKALETECH
- `MotionQa` tests each hand and foot when the frame is taken. `handContact` clears wanted levels and moves the test person out of the doorway. `squadDetail` prints uncovered guards

### Final fixes
- `Preferences.mix` sent 0 as the music level, so the loading track played silently. Added a saved `music` level (0.8 by default) and a Music slider
- `Klasp.scan` gives a loose main-hand weapon the prompt over a body within 2 m of it, when the player looks at both about equally. The body used to win
- `Enforcement.followShots` answers three or more shots in 8 s inside the city, even with no reported crime nearby. The gun range is excluded, and a gun's own noise limits how far it carries
- `Breaches`: the officer who plants a charge moves clear along the wall, and the charge waits up to 3 s for them
- `Apprehension`: a suspect who gave up stops waiting when no officer is left, or after 14 s when the nearest one is in another fight
- `Contracts`: a crew's current leader may approve a contract at any rank. The GDD gives this to the top two tiers, but Kinfolk, Demonios and Yakuza have nobody that senior in DevCity
- Residents can offer the first contract job, police and medics cannot
- Shortened notices, prompts, refusals and conversation replies. Not reviewed in pictures yet
- The `invisible` command now ends fights, hunts and grudges against the player and clears what residents know of them. They no longer turn to look, muggers, adversaries, hired killers, shop staff and compound guards ignore the player, and footsteps leave no dust. Added the `goneIsGone` check
- `compile.sh` also compiles the engine's terrain classes. Added the `gunOffTheFloor` and `musicPlays` checks

### Test status at close
- Passed: `clothingEconomy` 30/30, `marketNeighbours` 9/9, `compoundOffice` 16/16, `compoundWarehouse` 16/16, `compoundBatch` 11/11, `compoundBook` with `compoundRivals` 37/37 and `compoundBoth` 18/18, all on earlier code
- Passed: `dispatcher` 21/21, `breakPolice` 13/13, `crewSilence` 10/10, `loudRobbery` 28/28 (one run), `musicPlays`, `squadManhunt`, `squadWar`, and `squadDetail` with the boss covered 91.9% of the time (one run)
- `gunOffTheFloor` 5/8: all five guns that fell were picked up within 0.1 s. In the other three trials an officer went down without dropping a gun, cause not checked
- Not passing: `contracts` 55/60 together with the pickup check. A Mafia approval was refused once ("Not now."), and the held money and the player's own commission and refund failed
- Not passing: `squadHoldout` (66% indoors, needs over 90%), `handContact` (36 of 37, and people entering the General Store from one side rarely touch the handle), `breakLoud` 11/12 before its fixes, and the charge breach (left wrist, 48 of 411 frames, before the hand test was corrected)
- `squadHoldout` stopped counting people in custody or giving up as leaving the house, so newer scores don't compare directly with older ones
- Frame times at 1920 x 1080: mean 21.1 ms (47 fps), 99th percentile 52.5 ms, worst 112 ms. The morning plaza and the plaza battle run at 37 fps, and AI was the largest simulation cost in 126 of 129 slow frames. Not fixed
- No result: `breakNight` and `contractHit` stopped partway, cause not confirmed. `contractYou`, `compoundYield` and the second `brickle` run could not start while the engine library was missing. Later queued runs were stopped when the PC ran low on memory
- Not run in game: `breakPushy`, `breakQuiet`, the redrawn Brickle, the three DevCity compounds, Yakuza looks and speech, raid decisions, SWAT hold and pull-back, officers' chase choices, interface sounds, the fitting room fix and compound saves after the last fix

## Alpha 0.0.1.9 - Room to Fall

Developer: Shadow

- Prioritized firsthand murder reports, retained independent accounts on existing incidents and added a phone fallback when witnesses cannot reach an officer
- Revised Tropica?s sunrise, daytime, sunset, dusk and cloudy lighting, reduced clear-weather haze and shortened rain streaks
- Restored baton selection when an officer approaches empty-handed and cleared dodge immunity on knockout
- Added interruptible KLASP petting and scolding for cats and dogs, with trust and retreat responses
- Routed menu and inventory feedback to ten recorded UI sounds while keeping device sounds separate
- Bound wound flow to rotating bones, delayed deposits until droplets land and shared a limited supply across wounds
- Smoothed cover entry, corner turns, melee combinations and grapple releases
- Adjusted Sydney's landing brace and taught responders to stage outside recently confirmed danger areas
- Added per-arm contact hysteresis to Sydney and protected ledge reaches during airborne motion
- Split wound timing by opening, saved remaining delays with legacy fallback and limited cascading runoff
- Reworked selector layout, equipped and hover feedback, magazine display and contextual actions
- Connected offshore sea height to Sydney through an optional buoyancy command extension. Kept voxel water and equipment-dependent lift
- Added wet pool growth, irregular edges, satellite droplets and per-source evidence merging. Preserved the killing charge for follow-up shotgun pellets striking the head
- Added 25 modular furnishing models, opened housing and workplaces on the development map and allocated beds, door access and shifts for local residents. Preserved shelf appearance through damage
- Added a firearm locker with transfer previews and equipped weapon details. Added a flashlight option sharing the laser mount, priced at 300, and fitted newly issued police and military weapons
- Updated phone hit regions, title fitting, gallery controls and contact navigation. Split cash and search prompts into distinct tap and hold regions with hold progress
- Limited military force authorization to the assigned suspect during a live emergency and moved contact checks after recall
- Adjusted the EMS approach so partners can close gaps before reaching the casualty
- Added officer recognition of witnessed weapon drops and nearby evidence collection. Kept the criminal case active after disarming
- Updated robbery decisions for injury, proximity and weapon pressure. Added an isolated city test runner for individual incidents
- Restored bare-handed glass impacts and stopped repeat contacts within one swing
- Added paired conversations with shared prompts and replies selected by time, weather, injuries and visitor traits. Connected both speakers to gesture animation
- Selected apartment furnishing sets by room dimensions and available doors instead of unit names

## Alpha 0.0.1.8 - A Lot to Unpack

Developer: Shadow

- Expanded the market catalog to six commodities. Kept package_a through package_c for existing saves. Added stack metadata for three cosmetic grades and loose or sealed presentation
- Added quantity-based voxel variants for inventory and ground items. Added staged player handling, single-unit consumption and a transition from rolling to the existing smoke controls
- Added possession observation and restored pending reports for witnessed deals. Added incident tracking for drug charges
- Added daily quote expiry, bounded bargaining, cash-only settlement and stock previews that preserve stack metadata. Added preflight checks to locker transfers

- Added supplier and customer panels with lot previews, numbered choices, proposal budget, order countdown and explicit confirmation. Added marketViews to the city acceptance harness
- Integrated tier footprints into grid placement, expansion, rotation, removal and sorting. Added capacity overflow and partial removal regression coverage. Fixed a runtime icon upload lookup found by the first live market run
- Added nested bag discovery at booking, aggregate seizure measurements and case fine persistence. Evidence storage now expands before seizure instead of destroying overflow

- Removed the independent 12/20 unit cap and the lining offer. Purchases and locker transfers now depend on available shared grid space. Kept the legacy upgrade flag readable

- Connected confirmed exchanges to cash reach poses and the actual transferred lot. Added order completion history and once-per-customer daily trust. Dealer participants no longer receive blanket witness immunity for unrelated incidents

- Integrated civilian eyewitness temperament, trusted confidants, interruption of activities, gossip and remembered KLASP reactions. Added context-sensitive greetings, short hand and head gestures, apology memory and per-encounter provocation counts
- Made body retrieval yield to nearby gunfire. Added crew staging and recovery remarks
- Gave direct replies priority over ambient speech and added non-repeating lines, facial responses and closer crew regrouping
- Changed package quote calculations to round once at the final price. Added full precision to saved quotes and retained old integer quote support

- Linked NPC custody to issued clothing and drug seizure. Added saved personal clothing records and intake seizure of worn stolen outfits
- Registered eight tops, seven bottoms and five pairs of shoes in finite retail stock at $25 to $65 each. Appended construction IDs after legacy and uniform entries and kept seeded appearance rolls stable
- Added garment-specific textile, seam, pocket and shoe details and a repeated unlockall clothes check for the twenty lines
- Moved dog gaze and sniffing to simulation and aligned ray tests with torso pitch
- Added six transient intoxication profiles, idle civilian use of personally carried loose goods, contextual replies and stronger gestures after repeated use.
- Added unlockall drugs with completion, capacity preflight, inventory accounting and a repeated grant scenario
- Refined the shared hair cap, scalp gradient, jaw contour, moustache crest and painted stubble. Added a reusable salon portrait sheet
- Added parcel seams, bottle markings, paper stamps, case bands and distinct loose powder surfaces. Added checks for effect activation, repeat exposure, expiry and the first inhale

## Alpha 0.0.1.7 - Off the Leash

Developer: Shadow

- Cleared the K9 team's own pursuit duty on dog death, removal and team reload while preserving replacement duties
- Prioritized Mafia warnings when a member remembers the player's crime and the player is wanted. These warnings no longer grant greeting reputation
- Added seeded Italian and Sicilian names for generated Mafia associates, curated appearance choices and 61 situational Family lines for social interactions. Kept story names and existing recruits intact
- Added a profile population seed before city construction, retained officer names by roster key and preserved the authored identities for older profiles. Applied a 90% male probability to generated patrol and tactical officers
- Added permanent death processing to the DevMap census. Replacements draw from locals (60%), tourists (30%) and vagrants (10%) and receive independent IDs, funds and appearances. They enter through normal pedestrian arrivals. Replacement links persist across reloads and recoverable casualties retain their places
- Added shared activity selection and reservations across 26 fixture kinds. NPCs score available objects by distance, temperament, visitor status and fatigue. Added player use, navigation checks and interruption handling
- Added local alerts at news boxes and notice boards, outfit summaries at mirrors and directions to nearby gathering places
- Added shared street damage reports, saved report status and duplicate rejection. Public Works weighs reported fixtures at 35% of their distance when choosing repairs
- Added context-specific Police, SWAT and Military dialogue. Linked announcements to the commander's department and the current incident's enforceable warrant
- Changed investigation completion, assignment cleanup and route failure handling. Added a nonlethal approach for stationary wanted suspects who keep a gun lowered
- Changed canine gait timing to follow simulation ticks. Added articulated paw models, speed-dependent footfalls, faster turning and directional body, head and limb hit volumes. Added bite contact checks, scent reacquisition and injury withdrawal
- Added live checks for a civilian shot by the player, the police response through return to patrol, replacement identity persistence, object contention and working dog locomotion and hit testing
- Added a regression test for profile persistence

## Alpha 0.0.1.6 - Shore Leave

Developer: Shadow

- Tuned Sydney for asymmetric bracing, forearm yield, wall contact, less flailing near the ground and balance corrections after standing. Cleared stale recovery state on subsequent falls. Extended the native lab with movement impacts, obstacles, slopes and configurable joint response. Added paired frame replays and regression limits for eight scenarios
- Retimed the first human stride and contact correction. Added startup velocity and frame coverage checks to MotionQa, species-specific gait changes and new plaza, conversation and coastal scenario behavior
- Updated the ocean surface and swim sampling, wind-driven volumetric mist and smoke, dense fog and hydrant spray
- Added 18 street fixture models with material-dependent failure, impact deformation, rigid detachment, loss of power and pressurized hydrant lift. Added persistence for damage, pressure, repair supplies and carried kits
- Assigned Theo Grant to construction at the warehouse with a hard hat, safety stripes, repair supply purchases, travel and city wages. Added city checks for repairs, street damage, air and locker grants
- Added unlockall weapons and unlockall clothes to the console. Changed corpse searches to separate pocket cash from held item searches. Moved taken outfits directly onto the character with a separate inventory indicator
- Added crew regrouping on EMS approaches and hover cues to title and pause menus
- Reserved curb clearance while native block updates are queued. Added Inez Vega to the plaza without changing the 500 NPC population target
- Added eight synthesized voice profiles combining two registers with neutral, projected, warm and gravelly delivery. Applied role-specific modifiers for officers, service staff and construction with individual pitch variation
- Added patrol radio check-ins, street scans and pedestrian greetings. Cleared old seating and leisure poses during patrol. Cleared inactive scene markers and interview state when an investigation ends
- Added a witnessed killing stress scenario using an NPC-attributed fatal bleed, civilian reporting, patrol attendance and scene release checks

- Recomputed foot contact during acceleration, preserved the swing phase when a shuffle becomes a step and smoothed free NPC wrists.
- Added species-specific paw placement for walks and trots, terrier joints, owner-relative tracking, sniffing and grooming. Added every-third-frame pet and walk capture options.
- Expanded leisure reservations to the court, diner and beach. Added sunbathing, reading, map checks, selfies, water breaks and smoking. Updated phone release and rain interrupts.
- Added individual saved 12-cigarette packs, inventory actions, KLASP hold and discard, shared NPC use, health ticks and smoke particles. One cigarette lasts six seconds of cumulative inhalation. Packs cost $6 each.
- Added deterministic synthesized dialogue sounds with filtered envelopes, punctuation and speaker variation. The reveal clock also controls mouth opening.
- Added four department shirt colors and back lettering. Adjusted tactical plates and webbing. Added 20 console commands for visiting locations, changing weather, issuing uniforms, testing speech and obtaining packs.
- Coupled buoyancy and long waves, varied breaking surf, revised haze and Tropica colors. Added a local lighting and motion gallery generator.

## Alpha 0.0.1.5 - No Thanks, Officer

Developer: Hoodie

- Fixed the crash while walking around. A visitor leaving town in the middle of a scenario lost their routine while `Scenarios.update` still wrote to it. Both crash reports on disk show this fault.
- Stopped dogs treating people near them as a threat. They now defend only after a person hurts them, their pups or their owner. Strays and pets both follow this rule.
- Fixed the Military response at six stars. Soldiers now run until 55 m from the last contact instead of bounding 14 m at a time from the base. A new emergency turns round soldiers still walking home. Soldiers fire from one side of the suspect, because the full ring put them in each other's line of fire. Half of them keep shooting while the rest take cover.
- Stopped soldiers fighting Police officers and Police dogs after a stray round.
- Tied stars, heat color and identifiers to one case through `Enforcement.shown`. Identifiers stay visible during heat. The developer command for zero stars also closes the crime scene.
- Added fine refusal. The first refusal clears the stars and heat and leaves the debt. Refusing again while a debt is outstanding is a custody offence (`FINE_DEFAULT`). The refusal is saved. Removed the four minute deferral it replaces.
- Set the search time to 30 seconds for each star of the case's peak, as the GDD specifies. It was 60 seconds plus 25% for each extra star.
- Host incident at 18:45. Four game processes in parallel made the development PC nearly unusable. `tools/city-par.sh` now runs one process at low priority, records RAM and GPU load and stops if memory runs low. See docs/testing.md.
- Added regression coverage for fine refusal and custody

## Alpha 0.0.1.4 - House Calls

Developer: Shadow

- Prevented a Police stop from opening a case against someone with neither an outstanding case nor a bounty. Added witness diagnostics and guarded the subsequent fine check when no case exists.
- Adjusted deep-water sprint recovery and buoyancy during a hold. Removing a dead shark no longer inflicts the failed escape penalty. In street35 the swimmer broke free, returned to the beach with 7.9 health and cleared the pursuit.
- Separated pet walk timing from other leisure activities

- Connected the island rim to the offshore water surface. Corrected swimming at the native map boundary, diving at neutral pitch and the transition back onto land. Added coordinated shark pursuit, jaw motion, swimmer struggle poses, a side camera and a KLASP escape check. Residents struggle using stamina. Bites use the ordinary injury and death paths.
- Bound up to eight bleeding sites to body joints, including stump locations. Flow varies by wound and remaining supply. Circulation stops at death while residual blood drains. Restored wound marks, lost limbs, bleeding state and dispersed blood on load.
- Added a bounded blood concentration field for rivers and the ocean. The renderer reads pigment from the flow texture alpha channel. Corrected the flow sampling scale, updated both water materials and rebuilt the native Windows renderer.
- Corrected keypad approach and wrist placement during break-ins. Adjusted knee bends, heels, wall bracing and transitions to restraint poses. Separated the time spent waiting for scene clearance from the time spent treating a patient. Redirected ambulance partners to the attending medic.
- Added plaza and park scenario points with temporary reservations, facing targets, conversation timing, phone use and covered stops. Seeded two owner relationships in new games. Follow commands and ordinary animal needs govern the pets between stops. Active reservations clear on reload.

- Fixed clothing previews retaining colors for empty slots. Restored the original facing direction and camera on close.
- Updated pursuit checks for retained red stars and the six-star lock through arrest. Separated previously sentenced obligations from new custody charges on recapture.
- Rebalanced the five Tropica sky keys, cloud shadows and low sun lighting. Broke up storm foam with existing noise samples.
- Changed title and profile navigation to ignore a stationary mouse after keyboard input. Returning from Settings restores the pause dialog and its selected row.
- Added panel approach diagnostics and a reach check

- Gave 27 weapon models distinct normal and suppressed mixes built from existing recordings. Checked peak levels and distinct output for all 54 combinations.

- Added per-tab shop selection and scrolling, outfit details and tax-inclusive prices. Added an interior lock approach for burglars.

- Added moving shore wash, more detailed foam, a defined low sun and shorter wind-driven rain streaks. Anchored splash positions in world space and reduced the base rain budget from 20,000 to 18,000 instances.

- Fixed the held-target lockout after melee by handing controls back after the two-second disengagement window. Preserved en-route EMS patient assignments on reload.
- Traced the one-star arrest escalation to the assault entry and a two-star floor on confirmed custody cases. Applied O02 and P02 to both.

- Shared gust velocity now drives plant bend and sustained sea wind. A 12-second exponential response filters brief gusts. Added depth-limited wave breaking, corrected the two-sided spectrum energy and tuned cloud cover, sunrise, day and sunset.

- Added the wind state and integrated drift to weather saves. Made the launch task depend on the runtime artifacts and included the engine JAR in the parallel runner snapshot after stale and mid-build class failures.

- Added a reusable sand margin for ocean maps and coastLook captures of the five Tropica lighting targets plus a thunderstorm. Reduced the clear-weather horizon veil and adjusted the low western sun and partial cloud response.
- Corrected FFT propagation direction, wake damping and shallow-water wave travel. Blended the offshore warp back to the deep-water field, protected wake sampling and slope calculations and included the displaced mesh in shallow reflections.
- Connected swell direction to the weather wind. Shared gust, foliage and wave response validation is underway. No release approval yet.

- Restricted follow-up breaches to interior doors within reach of a tactical officer. Preserved room accessibility when sorting search objectives.
- Replaced the EMS contact timestamp with accumulated treatment seconds. The save format still stores elapsed seconds and resumes a paid treatment without another kit. Added checks for depleted stock, an EMS state round trip, recovery across two scenes, inventory consumption and each responder returning to post.

## Alpha 0.0.1.3 - Hands On

Developer: Hoodie

### Fistfighting

- Rebuilt the unarmed melee controller on a data table of action families (`dark.melee.Rules`): push, slap, light, heavy, counter, shove, kick, tackle, held strike and surface strike, each with windup, active and recovery times, reach, health and balance values and a stamina cost. Technique poses are time-warped so their authored contact keys land inside the family's active window, so the table sets the timing and the clips follow it.
- Stamina is charged once at commitment, including on a miss. An action the fighter cannot afford is rejected. Untrained or exhausted fighters run a slightly slower clock.
- Contact resolution now follows the defender's actual state in a fixed order: parry, then frontal guard, then clean hit. A parry requires a fresh, stationary guard within 0.10 s of a standing punch, costs 5 stamina, forces the attacker into recovery and grants the defender a counter token. A frontal guard (120 degree cone) costs 5 stamina per impact and lets 30% of health and 50% of balance damage through. A guard raised within 0.20 s of impact also grants a counter. A heavy that empties a guarded fighter's balance breaks the guard.
- Added balance (0..100) per fighter, with regeneration after a one second delay and 15 balance restored on getting up. Clean light hits cause an additive flinch. Heavies, shoves and pushes cause a directional stagger. Running out of balance means a knockdown. A clean blunt blow that leaves an NPC at 15% health or less with no balance left knocks them out.
- Added evades. A fresh Guard press with a direction slips sideways (0.55 m) or steps back (0.70 m) over 0.35 s for 15 stamina, with no invulnerability. An evade timed against an incoming blow grants a counter. If there is no room, it falls back to a guard.
- Chains: a clean hit opens a 0.12 s chain window at the end of recovery. A miss adds 0.15 s of recovery and closes the chain. One press is buffered for 0.15 s.
- Added the social-lock openers. Attack while KLASP-locked on a resident with free hands now throws a slap (within 0.70 m, cheek visible from the front quarter) or a push (within 1.00 m). It never throws a punch or draws a weapon. If neither fits, the press is spent and the reason is shown. The KLASP prompt previews the opener.
- Running at a target turns Attack into a combat shove. Grapple while running from 1 to 2.5 m is a tackle that ends in a drive takedown, or a stumble on a miss.
- Grapple changes: ordinary control is capped at 2 s without a takedown under way. Holding Guard for a full second breaks a hold. The held fighter gets one reversal attempt per hold for 10 stamina. NPC holders commit to a takedown sooner.
- Fight keys (live only during a fight): E heavy, R guard (hold) or evade (fresh press with a direction), G grapple or reversal, Ctrl change position in a hold, F to struggle while held. These replace the old C, E and F grab, release and break-free bindings. Crouch is suppressed while in a hold so Ctrl is free to change position.
- NPC fighters use one of four starting styles (inexperienced, pressure, defensive, grappler) derived from their profile. Styles set reaction time (0.20 to 0.40 s), maximum combination length, and guard and grab tendencies. NPC defence (parry, guard or slip) runs through the same controller. Bare-handed NPCs no longer fall back to the legacy weapon swing or dodge.
- The hit sweep now allows 0.05 s past the active window for render lag, so fast jabs no longer pass through the target.
- Added a HUD block during fights showing stamina, balance and escape progress when held.
- Bare-handed NPCs now actually defend. The brain's fight loop was resetting the guard every think, so the melee controller's parries and guards never reached contact (a soak of 120 fight-seconds recorded zero). The melee controller now owns the guard for bare hands. Guard-heavy styles keep a shell guard up between exchanges while they have the stamina for it, and starting a strike drops the guard.
- NPC defence is chosen by style, with skill deciding whether it comes off. Inexperienced fighters cover up or back away and never parry, and they cover up for about a second after taking a clean hit. Defensive fighters guard early, slip and parry the most. Pressure and grappler styles sit in between. Previously defence scaled only with trained skill, so ordinary residents almost never defended.
- Holds keep the held fighter on the holder's floor height, and ending a hold levels both fighters and parts them by a body-width. Before this, overlapping capsules could leave one fighter standing on the other; a soak saw a 0.93 m height gap in 101 samples.
- Attack with a direction while holding someone is a takedown that way again (slam, drive, trip or hip throw). Attack alone strikes. A takedown that would make contact after the 2 s control cap is refused, and frozen (AI-disabled) NPCs no longer work loose of a hold.
- Ground strikes can step up to 1.1 m onto a body that slid away when it fell. Clean contact now counts as landed whether or not it costs health, so a push registers.
- Fixed a ConcurrentModificationException in the melee tick when a hit pulled a new fighter into the table mid-loop.

### Police, arrests and wanted

- Officers now arrest instead of only beating. `Arrests.mayTakeHold` starts the existing hands-on arrest (approach, takedown, F-mash resist window, cuffs, booking) from a fight. Grounds are any wanted level, a non-petty bounty, resisting, or an assault on the officer. At one star the officer closes to arm's length without baton strikes and takes hold as soon as the player is not mid-swing. From two stars the player must first be beaten down, exhausted, staggered, off balance or caught running. Other officers hold back while one has the player. An officer the player broke free from waits 6 s before trying again.
- Officers now arrest residents they fight. `Apprehension.takeHold` cuffs a resident who is worn down, staggered, knocked out or caught fleeing within reach, opening a case on the officer's own observation if none exists. A resident knocked out in front of an officer is handed to that officer to cuff where they lie.
- Downed suspects are no longer revived by police to be arrested. Officers stand down, request EMS and stand guard. If medics revive the suspect, the case resumes as a surrender. If the suspect dies, the case closes.
- Head shots and decapitation now kill outright, with no downed window and no field revive. Protected story residents still recover at the hospital later, but are never revived where they fell.
- Death now ends the wanted response. All linked incidents go dormant at zero stars, search and containment perimeters end, and officer awareness, hunts, fight targets and duties on the player are cleared. Law confrontation state (resisting, halt, defiance) is cleared, and any arrest or standoff in progress is reset. Old cases stay quiet for 180 s after recovery. Warrants, fines and sentences are kept. Booking now also clears officer hunts and fight targets.
- Wanted Heat now follows the response timeline. When a search runs out, the case keeps its tier as Heat, shown as red stars when police hold a usable description and black/red when they do not, for one world hour per retained star. Renewed contact restores the tier or higher. When the Heat runs out, unidentified cases close and named cases go dormant. At six stars nothing expires and the search never drops the tier; only capture, payoff or death ends it. Retained tier and expiry are saved.
- Officers taking hold of the player drop any punch they had in flight. At one star, with no lethal threat, officers never throw a strike at the player: the generic fight branch now hands back to the approach for the arrest. A trace showed the officer slipping from "closing in for the arrest" into "quick strike".
- Responding units now pull up in their own slots round the scene (golden-angle spacing on open ground) instead of on top of each other.
- SWAT now deploys only when a tier 4+ incident has had real contact or a team has requested it. A body discovered with no suspect no longer brings SWAT.
- The "Multiple casualties! I need every unit here, now!" call and the "They're all dead!" cry now require three or more distinct bodies within 15 m, instead of a severity score a single fresh body could reach.
- Police K9s are now treated as allies of officers. Officers no longer target or fight their own dog, including after it bites a suspect.

### Fixes

- Weapon sighting: drawing or swinging a weapon is no longer noticed by residents who cannot see it. The old 4 m hearing radius for draws let NPCs react to a weapon drawn behind their back.
- Controls: crouch could stop working because old preference files had traded Crouch onto Turn Around's chord. Bindings are now loaded as stored, then conflicts are resolved, instead of swap-binding them one at a time, which cascaded. Preferences format 5 restores Crouch to Left Control and Turn Around to Alt+S where they had been corrupted.
- EMS standby crews were created out of the simulation and only loaded when dispatched, so nobody stood in the hospital between calls. They now stream in and out by distance like everyone else.
- Walk styles: retuned Posh (no longer leans back with the chin pointed at the sky, and no longer has a robotic arm swing), Swagger, Masculine, Feminine, Thug and Police, so arm spread and hip sway stay within a natural range.

### Code

- Removed design-document section references from source comments across the codebase. Comments in the new code are short.

- Runtime version raised to Alpha 0.0.1.3.

## Alpha 0.0.1.2 - Hold the Line

Developer: Shadow

### Simulation and response

- Raised the runtime version to Alpha 0.0.1.2
- Initialized the existing animal policies, habitats and starting roster after city setup. This fixes the null policy lookup when the first Police dog spawns. Working dogs no longer generate livestock records.
- Restricted K9 dispatch during arrests, excluded incapacitated handlers, and added time for the handler to release the dog. An escalated pursuit checks movement. A search can still begin after contact is lost. Teams recall on custody, restraint, case closure or cleared linkage. Loading restores dispatch and discovery totals and clears temporary teams and trails.
- Preserved assisting officer references before clearing a group hold. Checked pin positions against door and mover clearance, and increased wall spacing. Recorded local stops that supersede a visiting officer's pending request.
- Invalidated world-space joint samples and velocity on relocation so the next physics tick cannot build a new ragdoll at the actor's former position.
- Routed EMS phone checks to the closest free crew leader. Kept crews assigned during initial triage, tightened treatment approach distances and allowed the partner to start care when first in reach. A kit already in use continues to work after stock reaches zero. Free pairs can relieve a distant crew before treatment starts. Medics try another side of the torso if a crowd keeps them just out of reach.
- Added optional save fields for the reporting officer, patient assignment and elapsed treatment. Old scene rows remain readable. Body recovery checks physical access, retries stalled assignments and directs partners to accompany the carrier. Treatment and recovery duties recheck arrival after displacement.

### Combat and interaction

- Committed bounded melee steps through the engine mover, corrected torso rotation for handedness and added elbow guidance. Swept contact now includes the entry and exit of the hit window, uses body-scale padding and checks for obstructions. Ground strikes track the simulated chest. Timely guards prioritize a compatible light counter.
- Updated the kick and ground strike poses. Adjusted unarmed resident approach distance, stance transitions, kick knee direction and where the follow-on fall impulse is applied. Separated the sparring area from previous test locations, preserved the inventory ledger when disarming test characters, and sampled physical poses during ground-contact checks.
- Closed active lockpicking on restraint or loss of tool access. Balanced the item ledger when a lockpick enters the kit. Added checks for loss of alignment and cancellation while held.

## Alpha 0.0.1.0 - Boots on the Ground

Developer: Hoodie

- EMS crews (`dark.life.Ems`, new): each hospital is staffed with crews of two (4 crews by default; the authored medic leads the first, the rest are hired Paramedics and EMTs on the clinic's routine). Casualties within 35 m and 5 minutes of each other are one scene; a scene of 3 or more is a mass-casualty scene and draws up to 3 crews (`wanted = min(3, (n+1)/2)`), a lone body one. Crews are sent nearest-first, work in pairs (the partner follows 1.1 m off the lead's right), treat at the patient's chest and head using `Reactions.torso`, collect bodies through `Remains`, and stage back while the scene is hot. A crew whose lead goes down carries on with the partner alone. Saved and loaded with the city.
- Police call EMS (`Ems.callIn`): an officer with the scene in sight within 30 m radios it in ("Dispatch, I need EMS at X. One down." / "mass casualty at X, N down. Send every bus you've got.") and reports the bodies. Otherwise a scene is called on a reported body or after 8 s. 911 EMS calls open a scene at the caller (`Emergency.dispatch`).
- Treating pose (`Rig`, `Actor.tending`): kneeling on one knee over the patient, both hands on the chest in a steady 1.8 Hz press with the body behind it; the partner's hands at the head. `Actor.tendStyle` adds TEND_FINE for fine work at a fixture (a lock, wiring): upright on a knee, the wrench hand steady, the pick hand raking in short strokes with pauses.
- Burglary (`dark.events.Burglary`, new event kind): after hours, a burglar picks a locked door away from the street (`pickLock`, kneeling at the lock, a LOCKPICKING offence seen only by whoever is about), goes for the alarm panel inside the entry delay, switches the cameras off and then the alarm, wipes any recording of themselves at the footage computer, empties the till bundle by bundle and walks off the way they came. Seen, or with the alarm going off, they drop it and run. Built from reusable pieces; an amateur variant skips the panel.
- Security (`Security`): an entry delay (`entrySeconds`, 30 s): an unauthorized entry into an armed building with nobody of its own there starts it, and unless the alarm is keyed off first it goes off as a break-in. Tampering is remembered with everything done while the system was down; the first staff member on shift walks to the panel, re-arms the alarm and cameras, relocks a picked door, reports the tampering and the losses, and an officer is sent out and the tape is reviewed. Tamper state is saved.
- The till (`Services.till`, `tillOf`, `tillStand`): opening the drawer, taking a bundle and closing it work for any actor with the same reach and drawer animations, not only the player. Theft from the till is booked against whoever took it.
- Duties (`Duty.within`): an optional arrival distance, so work at a fixture (a panel, a till, a lock) ends with the body square to it, not 1.2 m short.
- Checks, speed: section timings with the world/drawing split, the 15 slowest sections, a "rerun the failed sections" line, `build/logs/section-times.tsv`; `CITY_DRAW` (draw every Nth frame); `tools/city-par.sh` runs the suite in N balanced shards or named subsets in parallel JVMs from a frozen snapshot of the compiled classes, so the code can be recompiled while they run (`cityLauncher` Gradle task; `Shards` balances blocks by recorded cost).
- Checks, new: `resistBreakouts` (every contextual hold broken by mashing, ten struggles in a row, save mid-struggle), `emsScenes` (mass-casualty grouping, officer call, crews of two), `chaos` (seeded random gunfights against the police with invariants: blue on blue, bystanders hit, stuck units, ignored gunfire, abandoned cases), `burglary` (every piece of the break-in and the morning discovery, plus the amateur tripping the alarm), `animQa`.
- Motion QA (`MotionQa`, new): records the posed joints of any figure every frame and grades the motion for pops (joint acceleration about the pelvis), bone stretch, hands and feet in solid blocks, backward knees, hands through the torso, stiffness and NaNs, with limits set at "great, not just good". Results go to `build/logs/anim-qa.tsv`. First findings, carried to the next update: a one-frame knee snap in every walk (~2600 m/s2), the suspect's hand inside the wall during the wall hold, and wrist snaps in the dive and kneel takedowns.
- policeResidents check: the player's wanted level from earlier sections is cleared at the start, so hurt officers no longer flee the player instead of cuffing the suspect.
- Surrendered suspects are not threats (`AiSystem.threatFor`, `gaveUp`; `Apprehension.surrendered`): an officer struck by a suspect who has since given up doesn't fight or flee them, so the hurt officers nearest go and make the arrest. Badly hurt officers used to keep fleeing a 4-hp suspect who had surrendered, until an officer 50 m off was sent instead. The residents-as-suspects diagnostic now prints each officer's hp and leading goal score.
- An officer's last radio (`Apprehension.armedInSight`): as an officer goes down (within 2 s), they name everyone who was shooting at them from within 25 m, not only the shooter whose round it was. In the armed-group stress runs, two of three gunmen fired on the lone officer, put their guns away and walked off unknown to the responders.
- Door handles: the shoulder turn toward a handle off to one side is raised to 0.9, for a margin on double doors (the Ward doors came up 3.0 px short in the full run).
- Officer down (`Apprehension.step`, `wanted`, `nearestOffstage`): a resident suspect who kills or downs an officer on their case escalates it to all units, logged as "officer down; all units". The case then draws the full active-threat complement, and when nobody nearby is free it calls in officers from outside the simulated area, who are brought onto the street and make their way over. Before this, a suspect who killed the pursuing officer at the map's edge was left to one remaining officer.
- Taking in a suspect who gives up: the officer runs over when more than 6 m away and walks the last steps, and an officer hurt badly enough to be fleeing is passed over for the cuffing while anyone else can do it.
- Door handles (`Rig`): the shoulders turn toward a handle off to one side as the hand goes out (0.6 rad per unit of sideways bearing, eased with the reach). Heavy builds close in at double doors no longer stop short (handContact on the Hospital doors: worst 1.8 px down to 0.0 px). The residents-as-suspects check also prints the suspect's position and whether navigation can reach it.
- A suspect who has given up (`Apprehension.surrender`): the fight ends for everyone. The suspect is calmed each tick, and anyone still squaring up to them, such as a bystander they hurt, is stood down ("Back off! We've got them."). In the full run a 1-hp suspect fled the bystander still hitting her, the hurt officers fled the brawl as an active threat, and nobody put the cuffs on (diagnosed from the new residents-as-suspects diagnostic).
- Taking in a suspect who gives up (`Apprehension.surrender`): the nearest officer on the case moves in to cuff them, rather than the most senior one, who could be across the street. After a long fight (an officer down, backup arriving from all sides) the senior officer walked over while others stood by, and the 40 s grace ran out first. The residents-as-suspects check prints the case and every officer's state if nobody is in custody at the deadline.
- Surrendering resident suspects (`Apprehension.surrender`, `beside`): the arresting officer walks to a point at the suspect's side, 0.9 m out on the officer's side, as with downed suspects. They were sent onto the suspect's own spot, held short outside cuffing reach, and after 40 s the suspect was taken to be running again. Checks: removed the three unconditional diagnostics (stars, patrol waypoint, holdup handover), which now print only on failure; the street-fight check prints what every nearby officer could see when nobody was taken in.
- Crossfire discipline (`Firearms.unsafeShot`): the danger zone is now checked where each person stands and where they will be 0.25 s and 0.5 s ahead, from their velocity. A bystander running for cover used to cross the line in the moment between an officer's decision and the trigger (the armed-group stress check caught a round striking someone hiding 29.6 m out). Checks: the handContact door must be an ordinary one (no access rule or owner), and the armed group prints which officer was struck by whom.
- Scene investigators (`Enforcement` perimeter staffing): an officer guarding the scene boundary who is then handed the case's next task (the evidence inspection, say) is re-posted at the scene and stops being the boundary backup. Their SCENE duty used to be refreshed where it stood, out at the tape, beyond the 7 m a task's work needs, so the inspection stopped part way and never finished (ballistics: the case never got its class of round).
- Shared homes (`Services` home binding): there are more residents than houses (`Residents` assigns homes round-robin), but each house's locked Front door went to whichever resident was bound last, so everyone else sharing it was locked out of their own home. At bedtime they walked to the door, found no route and stalled ('paused to reconsider a blocked route': Hank Doyle and Omar Haddad in lifeSweep). The first resident now holds the door and the rest are added as keepers.
- EMS staging (`Recovery.npcMedic`, `hot`, `policeCase`): with shots fired within 30 m of a downed patient in the last 20 s, the hospital medic holds 25 m back on their own side until the scene is safe. Help still counts as coming, so the patient's longer window stays open. The medic also leaves downed suspects under an apprehension case to the officers, who treat and cuff them (`Apprehension.downed`). Before this, the medic walked into gunfights: a revived officer was hit again in the crossfire, and a revived gunman went straight back to shooting (the armed-group stress check counted the officer as hit by police).
- Door handles (`Rig`): the reach lean for a HANDLE builds faster with distance (0.75 per metre past 0.38 m, was 0.56; the cap is unchanged at 0.42 rad). A slight build reaching a handle close in and off to one side no longer stops a few pixels short (handContact worst 0.6 px down to 0.2 px).
- Checks: added diagnostics for the breach doctrine (when SWAT never breached: the sweep state, other live cases and each CLEAR duty), handContact (why the first reach wasn't made), the armed group (whose round struck which bystander) and ballistics (where the investigator went: post, goal, outcome and duty).
- Downed resident suspects (`Apprehension.downed`): the officer walks to a point at the suspect's side (0.9 m out, on their own side) and treats and cuffs within 2.2 m (was the body's own position and 1.8 m). The body stands on its own spot, so the officer held short at the nearest reachable point, often just over 1.8 m, and waited until the suspect recovered and walked off ('Police: residents as suspects').
- Roommates (`Leases.moveOut`, `rehome`): when the player's lease ends or the title is sold, everyone sharing the unit goes back to their own bed, as a revoked roommate already did. The roommate list used to be cleared with their home still set to the unit, so they walked every night to a door that no longer admitted them, and stopped at it.
- Social club access (`Services.doorAccess`): the clubhouse Office and Storeroom doors are built locked and had no access rule, unlike every other staff door. Nobody could pass them, the Family included. The boss could not reach his own office, and Family members found inside were shut in, standing for minutes (lifeSweep and 004 'Residents keep busy' caught Don Vito, Angela Conti and Tony Greco). Family members now pass both; anyone else is told it is the Family's.
- Checks: the soldier-contact check gives the rifle 1.5 s to come up after the decision to engage, and prints the soldier's kit if it doesn't. The adversaries check also clears residents' memories of the player's crimes from earlier sections, since grudges regrow from those memories. The mugging nerve checks retry a try that a passing patrol interrupted (up to three times).
- Incident ids (`Enforcement.newIncidentId`): incidents not opened by a crime's own event (an escape, the console's wanted level) now take their id from the event log, the namespace every crime's incident uses, skipping any id already held. They used to come from the entity counter (from 1000) or the request counter. `incident()` hands back an existing incident with the same id, so a new escape could be folded into an old, resolved crime with that number and never pursued. The checks' staged incidents use the same allocator; the A47 tier-4 failure was a new armed assault landing on an earlier, closed case.
- Shop talk (`ShopTalk`): officers are checked for a pair every 0.5 s (was 2 s). Two officers who strike up an exchange now stop where they stand and face each other for 7 s (an EVENT duty targeting the other, which also keeps them off another exchange). Timers ahead of the clock (`next`, `talkedAt`) are dropped when the clock goes back, as on loading an earlier save. Before, shop talk stayed silent for as long as the gap.
- Navigation (`Brain.goTo`): arriving clears `failStreak`. Someone who got there after failed routes was still counted as blocked.
- Checks: shopTalk runs in the day shift, takes only officers the department has not committed (one given the scene in the placing frame is swapped out), and keeps the pair at their spots. twoIncidents and shopTalk turn their bystanders toward the thief (one scene had drawn no witnesses). lifeSweep counts only people trying to get somewhere, not those at a post the engine's agent still reports as stuck. The adversaries check starts holstered and resets relations and the director at its spot, with a gated pacing diagnostic. A47 prints the tier-4 link before and after its tick, with the enforcement history.
- Takedown camera: the side-on framing now turns a fifth of a right angle (0.35 rad) toward the suspect's front, when that camera spot is clear. In a kneel or bow, the face and the hold both read, not two backs. `Arrests.framing` is public for the checks. arrestComply takes a shot through the player's own camera (`arrest-cuffed-player-camera`) and checks that the framing ran.
- Checks: handContact moves the player to its door first (door leaves exist only where the world is loaded; an unloaded door gave 108 trials with no reach). shopTalk waits up to 40 s for the theft to be on file, loads the meeting spot before placing the pair 45 m from the scene, and keeps them free. activeShooter samples the crowd at its 8-second mark even when the gunman is down sooner. Gated diagnostics: stuck walkers in lifeSweep (destination, nearby doors), and the breach summary (law state, door, case).
- Serving a sentence (`Enforcement.released`): only the cases opened by the booking (`bookedAt`, recorded by `booked` and by resident arrests in `Apprehension`, saved) stand down when the sentence ends. A case opened after the booking, such as an attack inside, now stands. Every case against the suspect used to be cleared, including one reported in the same moment as the release. Checks: A47 serves out any arrest from its earlier steps before the tier escalation, and checks that a case opened inside survives release.
- Dialogue: time-of-day greetings follow the clock (`Social.daypart`: Morning 04-12, Afternoon 12-18, Evening 18-23, otherwise a plain "Hey"). Before, calm residents and officials said "Afternoon." or "Evening." at any hour. Officials no longer greet with "Citizen." or "Ma'am. Sir.". Takedown barks and bystander lines no longer assume the suspect or victim is a man ("Get them down! Grab an arm!", "Grab the other arm!", "Take them down!", "Are they - are they dead?"). The joke line "That's... not ketchup." is gone.
- Union disputes (`FactionOps.union`): a dispute is now identified by the claims behind it (`disputeClaims`, saved with the operations). If one is settled and a new one opens at the same employer between the Union's hourly moves, the new one is represented afresh and gets its own hour. It used to be taken for the old dispute and went straight to a stoppage with no representative.
- Leaving for good (`AiSystem.discard`): when someone leaves the world for good, everyone's memories of their crimes go too. A visitor who stole and went home left witnesses remembering a crime by nobody, and the world-state invariants failed.
- Hiding (`Brain`): someone hiding from a scene they fled (`fearOf` = themselves) no longer counts as found by their own sight of themselves. Gunmen who fled their own shooting were stuck re-hiding in place.
- Checks: the adversary recognition check starts from cleared relations, so earlier sections' grudges no longer take its director slot. The Union check funds the diner for its second case, whatever earlier sections spent. Gated diagnostics were added to the standoff and Family-recruit checks.
- Takedown camera (`Arrests.frame`): through the player's own arrest (GRAPPLE, RESIST, CUFFING), the camera eases round over about a second to a side-on view of suspect and lead officer, at a slight downward pitch (-0.22). It takes the perpendicular nearer the current view whose camera spot is clear. Any look input (`PlayerController.lookedAt`, new) hands it back for the rest of the hold. It does not steer during the approach or a break-free. Ground takedowns of the player shake the camera with the hit (dive 0.55, scaled by impulse). TEAM against a wall had been framed on the near officer's back.
- Line of fire (`Brain.inLineOfFire`): an officer or soldier about to shoot checks for anyone other than the mark within 0.75 m of the line, short of the mark. If someone is there they hold fire (`draw` reset), call "You're in my line! Move!" to a colleague or "Get down! Out of the way!" to a civilian, and sidestep about 0.5 rad round the mark for a clean angle. Found by armedGroup: one officer's round killed another.
- Line-of-duty property (`Law.crime`): VANDALISM, TRESPASS and LOCKPICKING by an on-duty officer or soldier are not offences. Stray rounds through shop fronts had booked the officer as a vandal.
- Apprehension re-aim (`Apprehension.go`): a duty moved more than 1.5 m now clears `arrivedAt` and wakes the officer, and a new reason makes a new duty. Re-aimed in place, officers had stayed 'arrived' at the first point, so every area-search ring after the first and every fresh sighting during a chase went unwalked.
- Door reach gate: residents reach for a handle within 0.78 m (was 0.85) and take the extra half-step first. No reach is made from within 0.3 m of a shut leaf's face (`Door.againstLeaf`). Freed, the leaf shoves such a body about 0.7 m back, and the hand closed on the air where the handle had been (found with a temporary probe: 0.26 m from the handle at the gate, 0.88 m at contact). handContact: 0 of 37 reaches short, worst 0.7 px.
- Dialogue: detectives and the homicide findings speak in modern police terms ("Gunshot wound. Close range, by the look of it.", "No obvious cause. The coroner will have to tell us.", "Not enough to charge anyone.", no more "the watch"). Rumours read naturally ("It's blocked up that way. You'll have to go round.", "locked up", "wallet"). Witness descriptions say "average height". The fines option reason no longer says "bounty". Repair requests use plain modern speech ("The building's damaged. Can you fix it?"), as do the county-line call and the detective's opener. The dead THIEF line in `Smashing` is removed.
- Checks: alarmSteps clears blood left within 60 m of the plaza by earlier sections; an earlier gunfight's blood had made its "little blood" scene a severe one.
- Takedown grips: the holder's hands now land on the body's surface, not its centre line. Turned, wall and kneeling holds take the back of the near shoulder and the elbow. DISARM grips the wrist in the small of the back. CALM takes the arm at the side, 0.25 m out. BENT_OVER keeps its press between the shoulder blades. The TURN second officer grips the far upper arm from behind. The holder stands straighter (lean 0.06 + 0.1·back, was 0.14 + 0.12·back), so the heads no longer meet. In the arm lock the free arm goes out to the side for balance instead of folding across the stomach.
- Takedown helpers: `Arrests.place` now returns whether the officer is in position. A helper more than 2.5 m out walks in on their STANDOFF duty (made running, re-aimed at the hold point each tick); it used to stand still. A helper takes the HOLDING pose only once there, so nobody grips the air from metres away.
- Door hold-open: `Objects.passing` counts someone within 1.3 m of a door as passing through only if they have somewhere to be. Anyone in the doorway itself (under 0.6 m) still counts. An officer posted beside a door kept it swung open for good (found by `handContact`: the hinges sat at ±1.45–1.75 rad between trials).
- Description matching (`Apprehension.described`): a live case (up to 2 h old) whose suspect is still only a person of interest carries a face and/or clothing description. An officer who sees a resident who fits it (face within 14 m, clothes within 20 m, in sight) files the match as its own source: 0.5 for one fit, 0.6 for both. They call out and turn to them, and the stop follows from the case. Enough to stop and question, never alone enough for a warrant. A change of clothes or a mask genuinely helps. Counted in `Apprehension.matches`.
- Checks: `handContact` waits for the figure to come to a stop before each reach, and the debug probe is removed. With the door fix, the handle lean and the symmetric hand choice it passes 54/54. `takedowns` takes `TAKEDOWN_ONLY=<KIND,...>` to stage a subset. On a failure, armedGroup prints each shooter still up, their case, its officers and its log.
- Reach lean: a HANDLE reach measures the lean from the leaf's live handle pose (not `grabX`) and may lean up to 0.42 (other reaches 0.33). The last low, far handles came within reach. Both hands free, the nearer shoulder's hand takes the handle (`hf[0] < 0`, was `< -1.5`).
- Scene panic (`Alarm.fear`): the scene's own anchor and anyone who fired in the last moments (`PoliceArms.firedRecently`) no longer take scene panic. A gunman fled their own shooting as a bystander ("running from Maria"). A scene with no anchor is feared as a place: `Brain.runFrom` runs from `fearX/Z` when the feared actor is the runner, and the outcome reads "running/hiding from the scene".
- Held and cuffed arms (Rig): the hands' target is now within reach (shoulderX − 2.6, −6.0, +4.6 behind; was −0.7, −8.6, +2.9 at full stretch), so the elbow bends and folds back. The straight arm had run from the shoulder through the chest, reading as a block across the front in every standing hold.
- Held head (Rig): while HELD or CUFFED the head no longer follows the camera's `aimYaw` (up to ±1.2 rad). It stays over the shoulders: at most 60% of a ±0.45 glance, plus a 0.38·struggle toss from side to side, blended in by `restraintBlend`. A player in a turned hold had their head twisted a quarter turn to the camera, so from the front the body looked to face forward with an arm across the chest. `takedowns` with `TAKEDOWN_ONLY` also takes side and rear shots of each hold.
- Wanted cue: imported `WANTEDHEAT_TEXT.wav` as `ui.wantedheat_text`. `City.wantedCue()` plays it, rate-limited to once per 0.4 s, for anything that adds wanted or heat: a star gained (`City` star watch), a new heat identifier (`CityHud` wanted panel), "Seen by police" / "Reported" (`CityLaw`), a warrant issued (`Enforcement`) and a resisted arrest (`Arrests`). These used to play `wanted_identifieradded`. Residual Heat now shows a red "HEAT" label beside its star for 5 s after it settles, sliding in and fading (GDD 4.19.1.6). Settling into residual Heat is silent, since it isn't a gain.
- Dialogue pass: `rpg.ai.Dialogue` is cut to its live paths. Conversations with the player go through `dark.Services`, so `greeting()` and everything under it had no callers (voices, trade lines, remarks, deed/wound/gear/moment talk and `data/remarks.json`); all of it is removed. Small talk keeps only lines for roles the city actually creates (LAWMAN, GUARD, HEALER, WORKER/soldier, MERCHANT, BEGGAR, MUGGER, CONTACT, residents), rewritten for a modern city. Gossip lines exist only for events that are still committed. Removed the police "EVICT" goal (an omniscient wilderness rule that ordered people out of the city by role), `Npc.leaveUntil` and the "ordered out" return, the carpenter/hunter/fence/thief/thug lines in Arms, Brain and Gore, and the fantasy wording ("I'm getting the guard", "Aye", "Halt!", "the lads", "living by the blade", "The timber's alight!"). Stiff lines in `Social` were reworded.
- Checks: the armed `prep()` in the takedown stress test now mints its pistol on the item ledger and keeps the previous hand item (it had shown up as an item-conservation leak). breachDoctrine now grades the shopper on whether they were still inside when the first team went in, not on having been ordered out after leaving on their own. armedGroup prints who fired and whether the police have them named.
- Legacy cleanup: `Rpg` always builds its `dark.City`, so every `g.city == null` path in the rpg layer was unreachable. Removed them all (about 90 sites across Console, Main, PlayerController, AiSystem, Arms, Brain, CombatTactics, CombatSystem, Gore, ItemActions, Law, Corpse, Gfx, Hud, HudFragments). Also gone: the old bounty switch in `Law.charge`, the old jail sentence and breakout path (`escapePlayer`, the `law.escapeHeard`/`law.escapeSearch` tunables), `Arms.sheathed` and its three callers, the guard/lawman weapon warnings in `Arms.drawnAnswer`, `AiSystem.respawnCheck`, the old "Guards!" cry, the old eating and bounty chat lines, and the `theftBountyShare`/`assaultBounty` config fields. The two construction-time guards in `Rpg` stay.
- Pause close: the rest of the HUD waits for the panel to leave (`Hud.unpaused`, 0.55-0.9 s after the close) instead of popping back under it.
- Pause menu redesign (`HudFragments.PauseCard`): a full-height left panel over a dimmed, vignetted world. Heavy "PAUSED" title with an accent rule, choices set as menu type, and an accent focus bar on a spring (ω≈22.8, ζ 0.86) that glides between them. Player, clock and jurisdiction at the foot, key hints at the bottom. Its motion is keyed to the measured RMS envelopes of the new recordings (`pausemenu_open` 1.17 s: silent to 0.15 s, peak 0.35 s, gone 0.75 s; `pausemenu_close` 1.32 s: peaks at 0.45 and 0.65 s, gone 0.9 s). The open runs backdrop 0.10-0.40, panel 0.15-0.45, then choices staggered 0.05 s from 0.25. The close runs choices out bottom-first from 0.05, panel on the second hit 0.30-0.70, and the backdrop lifts with the tail 0.40-0.90. The card keeps the dialog it showed while it plays its close, and the close sound is skipped when leaving to settings or the title. `open_pausemenu` was retired.
- Log-in arrival (`Hud.arrive`): `Main` calls it as the session starts. It plays `ui.initial_login` (8.15 s, peak at 1.75 s) and lifts the loading black from 0.15 to 1.9 s; HUD fragments (all but the console) follow in to 2.6 s.
- Door handle reach: NPCs reach for a handle only within 0.85 m of it (was 1.05 m, which was past arm and lean). The leaf now starts moving 0.08 s after the hand lands, and with both hands free the hand on the handle's side takes it (decided in figure space). handContact now also stands in at 0.45 m. The reach debug print is removed.
- Death music: imported `deathmusic.wav` as `ui.deathmusic` (3.7 s, the length of the death sequence). `PlayerDeath` plays it on the UI bus as the body goes to Sydney. It used to ask for `ui.Death`, which never existed, so death was silent.
- Takedown surface probe (`Arrests.solidAt`) tests physical solidity (`vox.solid`), not line of sight. Glass read as empty, so a shop window above its sill was taken for a counter (BENT_OVER) and a glass frontage was never a wall.
- Search hand-over keeps who was ordered out: `Enforcement.orderedOut` per incident seeds each new `Sweep`. When the soldiers' search replaced SWAT's, the shopper SWAT had sent out was forgotten.
- Door handle reach: with both hands free, the hand on the handle's side (figure space) takes it. A right hand reaching across to a handle on the left fell 9–15 px short. `handContact` now waits for the door to stop moving between trials; a leaf still swinging shut had moved the handle away from the hand.
- Contextual takedowns (`Arrests.Takedown`, `Staging`, `choose`, `stage`). Every arrest, the player's or a resident's, picks its hold from the place and the moment:
  - **How the space is read.** In 16 directions the chooser sounds a wall (solid at 1.1 and 1.6 m within 1.3 m) and a waist-high surface (solid at 0.85 m, clear at 1.3 m). Open ground means clear at 0.4 and 1.2 m all round to 2.2 m. It also reads running, crouched or in cover, weapon in hand, surrender, and free officers within 5 m.
  - **The eleven holds, in priority order:** DIVE (running), PILE (3+ officers, open ground), DISARM (armed), CROUCH, BENT_OVER, WALL, KNEEL (compliant, open), TACKLE (open), TEAM (a second officer, tight space), TURN (room behind), and the CALM default (officer at the side, nobody turned or moved).
  - **Angle.** `Arrests.angleOf` gives FRONT, BACK, LEFT or RIGHT by the suspect's facing. A fall goes away from the officer, and `twist0` makes it land face down, on the back or on a side. The officer rolls them face down before the cuffs (`proneTwist` → 0). Turns go round past the officer's side, through a half or quarter turn. The officer takes the shoulder of their approach side (`restrainSide`), and wall pins turn the cheek away.
  - **Rendering.** New `Actor` fields: `restraintStyle` (R_TURN, R_WALL, R_PRONE, R_BENT, R_KNEEL, R_TEAM, R_ARMLOCK), `proneTilt`, `proneYaw`, `proneTwist`, `restrainSide`. Gfx lays the figure about the hips along the fall heading and rolls it about its length. Rig poses each style: palms on the wall, fingers laced behind the head, arms out on the ground, an arm apiece, the arm lock, and the officer kneeling across the back or leaning over a counter.
  - **Staging.** Officers are moved with `Rpg.nudge`, a body shift that does not reset the pose. On a dive the officer lands on top, then comes up to a knee. PILE adds officers at the legs and the head, TEAM a second officer at the other arm. DISARM strips the weapon and drops it at the suspect's feet (commit ArrestDisarmed). Grapple time is per hold: 1.35 s for a fall that needs a roll over, 0.9 s from behind.
  - **Odds.** `Takedown.hold()` adds from -0.1 (calm) to +0.5 (pile) to the window's coefficient. Taken from behind is +0.1, from the front -0.05.
  - **Residents (streamlined).** The same chooser without TEAM or PILE and with no QTE. A resident whose case is FLEE or FIGHT, who is fleeing, or who is fighting the officer is not compliant and gets the rougher holds, with a struggle shown until the cuffs. They are brought up off the ground or their knees before the walk.
  - **Checks.** `takedowns` finds each hold in town, plays it to the booking from set angles and checks staging, pin, roll and officer placement, with shots `takedown-<kind>-<angle>`. `npcTakedowns` covers a wall cuffing and a runner taken down. Both run in `allArrest`.
- Takedown motion pass:
  - **Physical falls (Sydney).** Ground holds (TACKLE, DIVE, PILE, CROUCH) are real falls. `Reactions.knockDown` drives the body along the fall line: 235 N·s for a dive, 205 a pile, 175 a tackle, 120 a crouch. It strikes the shoulder blades from behind, the hips from the front, and the ribs from a side.
  - **Landing hand-back.** `Arrests.land` hands the body back to the figure when Sydney reports DOWN or GETUP, when the pelvis is under 0.35 m after 0.55 s, or at 1.15 s. The landing is read from the snapshot: `proneYaw` from pelvis to head, and `proneTwist` from the shoulder line, `atan2(-ay, a·right)`, matching Gfx's yaw/tilt/roll order. The officer then rolls the body face down at up to 4.2 rad/s, easing in at the end. Officers keep 0.85 m off a falling body so they don't spin it. A body never given a ragdoll (not drawn) takes the old animated fall. Grapple is now 1.55 s from behind and 2.25 s otherwise.
  - **Sprung holds (`Rig`).** Each hold's lean, twist, roll and crouch is a target reached through a damped spring (ω 15, ζ 0.5, 8 ms substeps). A new hold adds a kick, so the wall slam, counter fold and drop to the knees overshoot once and settle, with no linear blending.
  - **Kneels.** True kneels in `Rig`: `State.kneelDown` moves the foot targets behind the hips by a shin length at ground height, with the knee pole forward. A held suspect made to kneel, an officer across a back (off knee up, foot planted) and praying all use it; before, a dropped hip folded the legs into a squat. While Sydney has the body, helper officers hold their ground and the arresting officer follows slowly at 0.85 m, so all ground falls land within 0.45 rad of the drive (a pile had been spun 1.91 rad by an officer walking into it). Check shots now frame from the front three-quarter first (`viewOf`).
  - **Break free.** `Arrests.release` makes breaking free a physical shove. Each holder within 2.2 m gets a Sydney impulse away from the player: 95 N·s standing, 120 off a body on the ground, ×0.75 for helpers, scaled by the resist coefficient. The kneeling officer of a ground hold is knocked down (`knockDown`); the others reel back (`struck`) and catch themselves. The old code shifted `n.x` without moving the mover.
  - **Struggle.** `Rig.heave` replaces the 9.5 Hz sines: a hashed pulse train 0.35–0.8 s apart, each pulse with its own strength, a quick rise and an exponential give. Held bodies breathe (faster and deeper while fighting). The holder leans in against each heave a beat later. Wrist wrenching uses the same pulses, out of step per arm.
- Escort unjamming (`Arrests.updateEscorts`), in place of the stall retry:
  - **Doors.** The officer opens any door on the prisoner's way within 3.5 m, unlocking station doors. `Objects.doorsForNpcs` skips anyone in custody, and the officer's own goal (the shoulder) never counted as passing through, so the station front doors stayed shut in their faces.
  - **Bystanders.** `clearPath` runs every 1 s and gives anyone within 3 m ahead and 1 m of the line a MOVE_ASIDE duty to the side they already stand on. The officer says "Step aside." / "Coming through.".
  - **Guided walk.** A prisoner stalled 3 s in the open is walked by the officer along `RuntimeNavigation.route(..., fine=true)` for up to 6 s: line-of-sight skipping, 1.25 m/s, the officer kept at the shoulder. An officer stalled more than 2.4 m behind is brought up the same way. Then both re-plan.
  - **Progress.** It is now measured against breadcrumbs (`Escort.fresh`: the last 12 spots reached, 1.2 m apart). Back and forth over the same few metres counts as a stall, which triggers the guided walk instead of masking the hard fallback. The doorway glide only takes a door whose far side is the next step or the gate; one off the route had ping-ponged a prisoner through the booking door for two minutes.
  - **Results.** escortToCell and escortStress pass 14/14. All 7 prisoners are walked in and none placed (it was 0 walked in, 7 placed).
- `Rpg.nudge` keeps the body on its standing surface (`standY`, within 0.6 m). Bodies overlapped by staging (an officer kneeling across a prisoner's back) were being pushed apart upward frame after frame, lifting both into the air.
- Escort doorway pass: after a 3 s stall within 2.2 m of a door, the officer opens it (re-keying it if locked, relocking when shut) and guides the prisoner through at 1.3 m/s to 1.3 m beyond it, then the walk resumes. The officer is back at 0.5 m on the shoulder.
- Escort queue: within 8 m of the station, an escort waits outside while an earlier pair is still walking inside. The officer says "Hold up. Wait here." and the prisoner is held in place, with progress refreshed so the wait is not read as a stall. Five simultaneous escorts had jammed the doors and the booking corridor (AE-00845). The officer re-keys locked station doors (bounds + 3 m) every second of the walk. Stall diagnostics name the nearest door and its state.
- armedGroup grades the members who fired (an officer killed by the first shot leaves the others as people who drew and ran). The officer's radio report covers every open incident of the shooter from the last 3 minutes, so the murder drives the tier.
- Escort pathing: `Duty.Kind.ESCORT` requires arrival. A stall (a door still swinging) no longer marks the prisoner "arrived, holding nearest" against a fixed target, which had left every escort standing at the station front door (AE-00843). At the right shoulder the officer takes the prisoner's heading.
- An officer's radioed observation (`armedInSight`) is reported straight to the incident as `officer:<id>` with appearance, at 0.95 confidence. The department knows it even when the officer does not survive.
- `Brain.unreportedCrime`: Family members never phone the police, and nobody reports a fight they were in (the culprit is whoever provoked them or whom they are fighting) (AE-00844).
- `Apprehension` area search: for serious cases (all units, or tier 3 and up), after 4 s at an empty last known position the officers fan out over rings of 14, 28, 45 and 65 m, 22 s each. Each officer takes their own sector and the sectors drift. Points come from `searchPoint`, which finds standable street points. `recognition()` makes contact on sight. The rings reset when the suspect is seen again or the case leaves LAPSED. `wanted()` is 4 officers from tier 4.
- `Apprehension.armedInSight` now also covers a resident who has recently fired, is shooting at an officer within 25 m (`fightTarget` or `provokedBy`), or whose round hit an officer in the last second (a dying officer's report). The crime is filed through the new `Law.witnessedBy(officer, …)` with the officer as direct witness and as victim when the shots were at them. The radio line names the situation.
- Idle stances (gamefixes: five contextual variations per NPC type): `Rig.STANCES` gives each `Gait.Style` its own set of five stances out of nine (adds radio check 6, hands crossed low 7, hands to the mouth 8). `Rig.stance` turns them over every 23 s. Below 6 C (`Rig.chill` set from `WeatherSystem.temperature`), civilians favour pockets or blowing into their hands; police and SWAT keep their first stance. Check `005 idleStances` with shots `005-idle-stances-*`.
- Brawls: unarmed NPC blows against an NPC keep the victim at 1 hp or more (berserkers excepted), the same cap as the police nonlethal rule (AE-00840).
- `Brain.unreportedCrime` skips crimes by allies (AE-00841). `People.make(MAFIA)` enrols the spawn in the Family org. `Roles.sameFamily` compares MAFIA records by org and ignores suspended ones. `Roles.enrol` is public.
- Escorts: the officer keys open any locked, non-cell station door within 2.2 m. It is marked auto-opened and relocks once shut. Arrival at the gate is accepted within 2.2 m of the outside point or 1.4 m of the gate (AE-00842).
- `Enforcement.distract` falls back to a point 3 m past the threshold, toward the building centre, when no room objective is in sight from the door.
- `ShopTalk.rested`: the check picks officers off their 40 s cooldown.
- Allies: `AiSystem.allies` covers companions, members of the same criminal organization (`Roles.sameFamily`) and people provoked by the same foe. Murder dread (`Brain.fearFor`) and the exposed-culprit report skip allies, and `Alarm.fear` skips anyone already in a fight of their own (AE-00837).
- `Apprehension.armedInSight`: an officer within 40 m who sees a resident with a firearm out who `PoliceArms.firedRecently` records ARMED_ASSAULT as observed and opens the case. The same suspect is held off for 30 s (AE-00838).
- `Arrests.putAway`: the officer's hands are emptied on the grapple and the escort, and so are the prisoner's (AE-00839). The player-difficulty clamp was raised to 1.9, so crowding and repeated attempts are not flattened by the cap.
- `Enforcement.distract`: breaching forces put a device into the deepest room objective in line of sight within 12 m of the door. SWAT use a flashbang. Soldiers use a fragmentation grenade only when no one other than the player is within the blast radius plus 1 m, otherwise a flashbang. `flashbang()` staggers everyone in sight within 8 m for 1.2-4.2 s except police and soldiers. Commits EntryDevice; `Sweep.flashbangs`/`frags`.
- Sweep commands: an entry-team member who sees a non-suspect inside the building gives force-specific commands and sends them out with a MOVE_ASIDE duty to 6 m beyond the door (`Sweep.ordered`, OrderedOut).
- `Arrests` escort diagnostics name the cause of a direct placement: took too long, stuck, or out of sight with loaded flags and distance.
- breachDoctrine is now part of `allArrest`, with checks for the entry device and the person ordered out.
- Interface sounds: seven new recordings from the Asset Queue in `sounds/ui/city/`:
  - `click_list`: row selection in the phone, shop and CCTV lists.
  - `inventory_moveitem`: an item moved in a grid.
  - `menu_tab_switch`: tabs in the settings, the character creator and the phone town tabs; screen-to-screen switches through the `GUI_SWITCH_TAB` alias.
  - `open_map`: opening the map.
  - `open_pausemenu`: the pause menu.
  - `phone_ring`: an incoming call rings every 2.2 s until it is answered, declined or missed.
  - `textmessage1`: a text message.
  - `open_map` and `open_pausemenu` declared a block align of 16 for 16-bit mono. The game copies were corrected to 2; the sample data is unchanged.
  - `menu_select` was refreshed from the queue.
- Fixes from the full16 regression:
  - Crossfire: `Firearms.unsafeShot` no longer skips downed bystanders (AE-00833).
  - Deadly force: `PoliceArms.deadlyAssault`. An officer who has been cut or stabbed in the last 8 s and is under 60% health answers the blade with the firearm (AE-00834).
  - Building takeover: a senior force restarts a building a junior force has finished searching. `Military.assign` picks the entry team from the soldiers nearest the door, from any fire team (AE-00835).
  - Cells: NPC prisoners get their own cell (AE-00836).
  - Helmets: `HairMeshes.helmet` builds a shell mesh for the SWAT and Military helmets (dome, ear guards, nape, brow lip, rails and mount or a cover band), drawn on the figure and the portrait.
  - Check robustness:
    - The 005 sweep accepts the pair partner as the room's owner.
    - 008 adversaries start from a clean regard.
    - The Union funded case sees the first dispute close.
    - 010 military contact sends the patrol off.
    - The armed group's officer is placed in sight.
- `dark.law.Arrests` (gamefixes: arrest and resistance mechanic): one system for every arrest. Player: APPROACH (the officer closes, `Duty.STANDOFF`; more than 10 m away counts as resisting), GRAPPLE (0.8 s; the officer is aligned 0.55 m behind on the same yaw; `Actor.restraint` HELD/HOLDING with a blend, struggle and the hold point; `PlayerController.hands` and `heldT` lock weapons, blows and steps; KLASP prompts are restricted), RESIST (a mash QTE of 3.2 s; 1 per press, 2.4/s decay, threshold 9 x a coefficient from stars, officers within 6 m, earlier attempts, missing health and surrender, clamped 0.8-1.55), then BREAK_FREE (the officer staggered 1.6 s and pushed back; `Enforcement.resisted` adds a star and resumes the pursuit; `Law.resist`; provoked) or CUFFING (1.8 s, irreversible, then `Law.arrest`). Commits: ArrestApproach, ArrestGrapple, ArrestResisted, ArrestCuffed, ArrestAborted, ResistedArrest. Standoff takedowns, KLASP surrender and "I'll come quietly" now enter it.
- `dark.klasp.Qte`: the general quick-time event. While one is open, `Klasp.press(POSITIVE)` goes to it; that is the INTERACT key, F by default, and every QTE uses it. It counts discrete edges with a decaying meter, a rate over the last second and an accessibility `assist` multiplier. `CityHud.QtePrompt` shows the bound keycap, which pops on each press, the meter and the time left.
- Rig: restraint poses. HELD/CUFFED put the hands behind the back, wrenched with the struggle, the body bent and twisting. HOLDING puts the hands on the held one's shoulder and upper arm.
- Resident arrests are escorted. `Law.arrest` hands a city resident to `Arrests.transport`, which picks the emptiest police cell (`cellFor`, one per cell while one is free). The officer cuffs them where they stand (2.2 s), then the prisoner walks ahead with the officer at their right shoulder (new `Duty.Kind.ESCORT` for both; the HELD goal runs it; 0.45 m tolerance). The prisoner waits when the officer is more than 2.4 m behind. At the gate the officer unlocks and opens the cell door, the prisoner walks in, and the door is shut and locked (EscortBegun, EscortCompleted). When neither of them is within 90 m of the player, or the walk is stuck for 40 s, takes over 7 min, or the officer is called away, the prisoner is placed in the cell directly. A 5 s audit returns held residents found outside the block. `CellBlock.npcHeld` and the player's booking cell (`CityLaw`) use the same occupancy.
- Checks (`allStress`): `arrestResist` (mash, struggle shown, locked out, break free, +1 star), `arrestComply` (surrender, no input, cuffed and booked), `escortToCell` (cuffs shown, walked in, door locked, a second prisoner in another cell). The 008 standoff check now waits through the arrest sequence.
- Military (GDD 4.7.10, 4.19.8.5): soldiers are combatants (`Npc.soldier`) with rank-scaled skills (34-46). A finite base armory (`military.armory`: 40 `assault_rifle`, 150 `rifle_ammo`, 40 `military_helmet`, 40 `military_vest`, new issued garments) issues each deployed soldier a loaded rifle, three boxes, helmet and plate carrier as real instances (`Military.issue`, `ArmoryIssued`); recall returns what is still carried at the post (`returnKit`, `ArmoryReturned`), spent rounds count as consumption, missing items and kit lost with a casualty are recorded (`ArmoryLoss`). Armory stock and outstanding kits are saved.
- Military deployment is split into fire teams of four in stable ID order: the first team and every other one advance on the incident's last known position by bounding overwatch (`Duty.Kind.PURSUE`, the moving pair steps up to 14 m in a wedge while the other pair covers, swapping when both are set or after 10 s, with "Moving!" / "Covering!" calls); the rest hold the containment ring, which now falls back to 16, 30 or 11 m when 22 m has no open ground instead of releasing the soldier.
- `Military.contact` (twice a second): a deployed soldier who sees the player within 60 m updates the incident's last position and contact time (shared with every unit on it) and calls contact once per acquisition. Force follows the permitted-action rules: an armed, shooting or soldier-attacking suspect is engaged (`AiSystem.provoked`, rifle readied through `PoliceArms.readyMember`); anyone else is covered ("Get on the ground!") and the nearest free patrol is asked to take custody (`Enforcement.respond`, every 20 s). Soldiers have no arrest powers.
- Availability keeps a soldier engaged with the incident's suspect on the assignment (down to 40% health) instead of releasing them on the first exchange of fire; release ends the fight and the search (`AiSystem.calm`). Soldier casings are marked as service discharges in `Forensics`.
- Console spawns rebuilt around the city's kinds (`Console.Kind`): civilian, tourist, vagrant, police (city or town issue by ground), swat, medic, soldier, mafia (joins the Family through `Roles.join`, pinstripe suit, pistol), hustler, mugger and berserker. Each is dressed through the wardrobe, armed and given a gait as the city's own of that kind, opens accounts and is placed clear of furniture. `spawnlist` describes each kind. The fantasy roles and callings are no longer offered.
- `dark.ai.Rampage`: a berserker (`Npc.berserk`) picks the nearest person in sight within 35 m every half second, provoked for ten minutes, firearm drawn; police, witnesses and dispatch respond through the existing systems.
- `give allclothes` (`Wardrobe.devAll`): one garment of every catalog and issued line not already owned, committed as `GarmentsGranted`.
- Engine 2.1.1: offscreen UI targets now carry a 24-bit depth attachment and portraits drawn into a target use that target's height and restore its viewport and projection. Phone heads were drawn without a depth buffer, so back and inner faces overwrote the front. The portrait shader gained a key and fill light (floor 0.72).
- Conversation: `Dialogue.talk` routes every NPC to the city conversation (after a pending witness appeal). `Services.talk`, `greeting`, `smallTalk` and `about` accept people with no routine. Removed the unreachable fantasy dialogue (tips, directions, dangers, news, day summaries, lawman reports and their helpers, 285 lines).
- Ambient population (gamefixes ghost-town bug, supersedes GDD 2.4.9's 30/15/50): targets moved to data (`population.dayTarget` 72, `nightTarget` 30, `ceiling` 110, `perEvaluation` 3). Zone capacities raised to 14 (plaza/park), 7 (commercial), 5 (civic) and 3 (residential). `Population.moveOn` sends a settled visitor (60-150 s at a stop, seeded) to another zone, chosen by allocation shortfall, room, distance and a seeded whim; `Routine.postPlace/postPoint` are now mutable and `zoneSince` tracks the stop. The walk between zones is the street traffic. The 005 population check reads the constants.
- Radar: imported the two Asset Queue icons absent from the game (`apartmentbuilding`, `radar_propertyOther`; the other 37 already present by filename). Apartments use the building icon; every lease unit not held by the player shows `radar_propertyUnowned` with its price when on the market, or `radar_propertyOther` with its owner's name.
- Front menu (`TitleScreen`): procedural night backdrop (banded sky, twinkling stars, horizon glow, three parallax skyline depths with seeded windows that change every few seconds, warm and television-blue), a smooth left shade in whole-pixel strips, a two-tone wordmark with the release, a gliding selection band and accent bar, a divider over the description and a key legend. Footer text uses the body face (the legal face dropped the "1" glyph at 14 px). `Main.VERSION` is now Alpha 0.0.1.0.
- `dark.law.Leads` (gamefixes: evidence-driven police): (1) footprints - an actor within 0.55 m of blood under 30 game minutes old soaks their soles for 10 strides (0.75 m), each leaving a `Gore.print` stain and a `Print` record (sole = shoe model:colour or bare, direction, walker as private truth); (2) "Inspect evidence" reads the longest non-victim, non-service trail within 40 m dated -2..+60 min: the case gets its footwear, the officer says the direction, and a live search moves its last known position to the trail's end; (3) blood from anyone other than the victim (non-service) within 25 m flags the case and queues laboratory work (240 min); the result names the bleeder only once custody has put a profile on file (`profile`, called at booking), as `lab:blood` (0.75 x 0.95); (4) the victim's carrier records: `Phone.carrier` (new, persisted, not the editable handset log) is checked for a call with the player in the 24 h before; `records:carrier` (0.3 x 0.8) can reach person of interest, never confirmation; (5) booking reads seized stolen stacks against open thefts by owner (`property:`). `Enforcement.match` adds footwear (when within 18 m) and visible injury channels (weights `footwear` 0.18, `injury` 0.12 via the channel data). Leads persist (`leads` section).
- Fixed: `Law.crime` never set `Incident.victim` outside the checks, so recovered rounds were never read by ballistics and victim-based logic was inert; the first person harmed is now recorded.
- Officer stops (`Forensics.Why`: GUN, WOUND, SHOES, RECHECK): beside the calibre stop, a free officer who can see the player asks about a visible injury (below 70% health or bleeding) within 120 game minutes and 160 m of a discovered violent incident, or (informed officers, within 9 m) about shoes whose sole matches a case's print trail. Each has oblique lines that state only what the case holds. Denying presence where witness or camera sources exist marks the case inconsistent (`Leads.inconsistent`); an informed officer returns within the hour ("Me again...") and the re-questioning is a weak report (`questioned:inconsistent`, 0.15 x 0.6).
- `Leads.remark`: an informed officer within 6 m who can see the player hints at a witness or camera placing for a case at person-of-interest or suspected stage (never confirmed), once per case per 6 game hours (`PoliceRemark`).
- Bank records: `Money.deposited` reports completed deposits; `Leads.bank` adds `bank:deposits` (0.25 x 0.8) when $1,000 or more was deposited within 24 h of a theft or robbery already linked to the player. Never the first lead.
- `dark.ai.Alarm` (gamefixes: escalate by blood, bodies, gunfire and severity): every 0.5 s blood (>= 0.25) and unrecovered bodies are clustered within 6 m; severity = min(3, 0.8 x blood) + 3 per body + 1.5 per fresh body (< 30 min) + 0.9 per shot within 30 m in 90 s (max 4, only with blood or a body). Steps: uneasy (> 0.4: stop, look, remark, memory), alarmed (>= 3: flee via fear, call it in to the nearest open case or report the body), panicked (>= 6.5: scream, flee, everyone within 14 m flees too, `Enforcement.escalate` widens the scene perimeter to 8 + 2 x severity m (max 30) and re-adds Secure the area). Service personnel, combatants, companions and people on duty are excluded; each resident reacts once per step per 6 m cell; sight requires the scene in front and a clear line.
- `Gait.Variant` (gamefixes: five animation variations per NPC type): BASE, BRISK, LOOSE, STIFF, HEAVY adjust lean, head, arm swing, sway, twist, arm spread, knee bend and elbow per person (stable by id); cadence is untouched so footsteps and noise stay in step. The player's chosen walk is unvaried.
- Military garrison (`Military.garrison`, every 0.5 s from `dispatch`): soldiers not deployed or returning take an activity by index and hour: 18-19 gate (`gate0/1`), 20-23 perimeter patrol through nine `patrol` waypoints (advancing on arrival within 1.8 m), 0-2 hold their post; others muster on their post 07:30-08:30 and 13:00-13:30, eat in the barracks 12-13 and 18-19, are in the barracks before 06:30 and after 22:00, and otherwise rotate in 40-minute blocks through drill (own post), rounds (the patrol loop), barracks duty and the yard (`yard0-11`). Activities set the routine's post; `returnToPost` now returns to the soldier's own post. Homes are bunks (`bunk0-51`, inside both barracks). `DevCity.militaryBase` gained the bunk, gate, patrol and yard points.
- Checks: A37 and the A47 pursuit scenario set daylight (the full run reached them at night, where a player at 5 m outside lamp light is correctly unseen); K06 settles any grudge an earlier section left Grace Bell with before the provoke scenario (her Adversary duty blocked the lock).
- Skin: the ballistic vest's marking follows its issuer by colour: SWAT black keeps the SWAT lettering front and back; Military olive gets a name tape with stitching, a subdued flag patch and a back tape; any other vest is plain.
- Alarm: scene seeds keep the `Remains.Body` record instead of an id packed into a float (ids above 2^24 lost precision and a lookup returned null, crashing the downed-dies check).
- Checks: `CityChecks010` (`CITY_ONLY=all010`): phonePortraits, spawnKinds, allClothes, militaryDeploy, unseenBehind, everyoneTalks, streetLife, mainMenu, leads, leadStops, walkVariety, mafiaArmed, alarmSteps, clippingSheet, garrison (eight hard combinations of hoods, collars, coats, masks, chains, eyewear, beards and the police, SWAT and Military issue; front, close and side captures). A37 and K06 failures print diagnostics. Spawned test people are stood down rather than deleted (deleting orphaned their items and others' memories, failing the world invariants). The A47 injury permutation includes PURSUE assignments.

- Random events (`dark.events`): `Events` is a director with weighted kinds (`Kind`: id, held, weight, start, cooldown, resume), a run lifecycle (`Run`: phase, outcome, KLASP actions, subtitle, presenting, threatens), checks every `events.checkSeconds` with `chance`, `minGapMinutes`, `graceMinutes` and a per-day cap, per-kind cooldowns, a history, `force(kind)` and save/load (`events` section). KLASP shows the presenting run's actions (red accent) through `Klasp.eventActions`; `Social.perform` routes to the run first.
- `Mugging` (first event): held unless the player carries at least `minCash` ($20), is outdoors and grounded, with no officer within 40 m and a clear voxel line of sight (`Robbery.officerNear`, facing ignored); weighted by night, darkness, crowd and cash. The mugger (crew reused, else `People.make(MUGGER)`) approaches from 22-34 m behind the camera on walkable, clear ground, draws the knife and demands the cash (ROBBERY recorded). Answers: "Hand over $X" (pocket, offer and pass gestures; the actual pocket moves through `Money.hand`), "Refuse" (nerve test, `nerve` 0.45, adjusted by armed player, onlookers and health: leave or fight), and any other response (draw, hit, run). The mugger stays in the world remembering the player; takings are owed back on arrest (`restitution`).
- `Holdup`: KLASP armed SPECIAL "Rob" on a resident within 5 m at gunpoint (not within 120 minutes of the last). Odds by `Social.temper` adjusted for their weapon, combat role, distance, the player's health and police nearby: comply (the cash pass timeline), flee or fight; relations -0.6 and a ROBBERY offence. Aborts if the gun is holstered or the player moves beyond 6 m.
- `Robbery`: shared timeline constants (POCKET 0, OFFER 0.75, MEET 0.95, DONE 1.6), the reach gestures (`Actor.Reach.CASH`, `PICKUP`), the transfer of everything in the pocket, the offence and onlooker counts.
- `dark.econ.Wallets`: each resident carries pocket cash by kind (beggar 0-8 to mafia 150-600, seeded, rounded to $5), topped up hourly 07-22 from their Checking, or once from `ext:households`; the hourly "cash from the bank" loop in `City` is replaced. `Corpse` searches move the dead person's ledger pocket to the searcher (THEFT unless ownerless).
- `dark.law.Apprehension`: police cases against resident suspects (SUSPECTED and above): SEEK (last known position, then address, lapse 60 min, abstract settlement after 45 min unloaded), CONTACT (free officers within 18 m recognise them), then an answer by temperament: SURRENDER, FLEE (foot chase, radio, lost after 10 s unseen, may give up tired) or FIGHT (baton unless armed; surrender below 30% health). A fleeing suspect who turns on an officer becomes a FIGHT. A downed suspect is approached, given first aid (`Recovery.treat`) and cuffed. Arrest: `Law.arrest`, custody obligations served, fines paid from the pocket, warrants IN_CUSTODY, held at least 240 minutes, robbery takings returned.
- `dark.law.Records`: groundwork for a law enforcement database screen (access: LAW_ENFORCEMENT role): person files with cases, warrants and obligations, the wanted list, search, per-person stars (worst live tier among SUSPECTED+ links, +1 when resisting) and star icon by response step. A police employee sees residents' stars overhead and "Wanted: N stars, warrant" in KLASP. Console `records [wanted|<name>]` and `event [<kind>|list|log]`.
- ROBBERY offence (fine 600, custody 6, tier 2, GDD O06) and alarm kind. City deaths no longer respawn (`AiSystem.respawnCheck`).
- `dark.ai.People`: the spawn factory extracted from `Console` (kinds, dressing, arming, gait, accounts).
- HUD: wanted stars and heat identifiers are the Asset Queue icons (atlas: `wanted_inpursuit`, `wanted_visuallost`, `wanted_copsresponding`, `wanted_suspectunknown`, `wanted_heatandsuspectunknown`, `wanted_heat`, `heat_identity`, `heat_accomplice`, `heat_outfit`, `heat_weapon`, `heat_cctvcloud`); the procedural star and identifier drawing is removed. `Enforcement.identifiers` now has five rows: identity, accomplice, outfit (the six garment slots read together: MATCH while at least half of what was described is still worn), weapon (new, from the description's weapon channel) and CCTV. Rows without an icon are not shown.
- The player's GANGSTER gait is labelled Masculine (`Gait.PLAYER_NAMES`; enum unchanged for saves).
- `AiSystem.discard`: removing a person for good (departed visitors on load, console `remove`) burns everything they carry, wear, have lodged or left on their corpse from the item ledger (these removals broke item conservation). `Firearms.firedBy` (rounds per shooter) and `hitLog` (shooter, struck) give an after-action record.
- Checks: `CityChecksEvents` (`CITY_ONLY=allEvents`: muggingComply, muggingAnswers, eventDirector, holdup, policeResidents, wantedStars) and `CityChecksStress` (`allStress`: activeShooter, fleeingSuspect), both in `all010`. Check payouts come from a declared `ext:checks` account instead of the in-world `civ:errands` kitty (drained by the full run, the shop counters failed with $0). `CityChecks.at(hour)` pins the clock (garrison rotation); A44, Military contact and alarm response set daylight; K06 waits for Antagonize's cooldown; the gunpoint check counts police rounds only.

- Emergency response tactics (from `CityChecksStress`): `Firearms.unsafeShot` gives trained shooters (police, SWAT, soldiers) crossfire discipline: anyone of no quarrel inside the shot's danger zone (the gun's aimed spread, max 0.2 rad, plus 0.55 m body width, from 0.4 m to the target and 15 m beyond as the backstop, the backstop only where the target has a line to them) is a blocker, so `Brain` holds the shot and steps aside or goes round (previously a 0.2 m ray to the chest, checked only beyond 5 m). `CombatTactics`: a trained shooter facing someone who fired recently takes cover first when not covered from them (re-evaluated after 6 s in cover, `Npc.coverAt`). `Apprehension.activeThreat` (berserk, or a non-officer who has fired recently): four officers instead of one or two, an "all units" call, engagement on sight with no contact step, backup drawn from within 250 m during the fight; a surrendering gunman is no longer berserk. A fleeing suspect who fights an officer (any officer fighting them joins the case) moves to FIGHT. A suspect under a case who is brought down is downed rather than killed (`Rpg` death routing) and `Apprehension.downed` sends the nearest officer to give first aid (`Recovery.treat`) and arrest; downed suspects were treated as dead and the case closed. Results: active shooter in a crowd went from 2 bystanders hit by police to 0, 2 to 10 responders, cover, flanking and bounding observed, the gunman taken alive; three unarmed thieves all taken into custody without a gun drawn.

- Item conservation: `Pawn.sell` burns the unit (the used shelf is counted stock; `buy` mints it again). Unchecked `store` calls that could lose an item when the pack was full now drop it at the actor's feet: `PoliceArms` (soldier, Mafia and officer holstering), `AiSystem` torch issue, `Brain` handover to the player, `ItemActions` unequip-to-equip, `Node` gathering, `Repairs` fees, `Market` locker withdrawal.
- `Rpg.teleport` expires every sight sample involving the moved actor (`Stealth.Aware.at`); `Stealth.sees` reused a sample under 0.25 s old taken from the old position.
- `Rumors.tell` is skipped while either party is in dialogue with the player or on an ADVERSARY, EVENT, STANDOFF, QUESTION or APPREHEND duty (a reply overwrote an adversary's confrontation line). `Adversaries.blocked` holds an encounter with someone the player exchanged KLASP actions with in the last 90 s within 8 m.
- Checks: `CityAcceptance.section` names the first section after which item conservation breaks (`Invariants.check(false)` leaves no event or report, keeping the run's seeded rolls unchanged); `LEAK_WATCH=1` checks every 30 frames and prints the latest world events at a change. K04 and the officer interview end any custody an earlier section left. Custody refusals read "Not while in custody."

- `dark.law.Command` (gamefixes: police defer to SWAT, SWAT to the military): `Force` PATROL < SWAT < MILITARY from `Npc.soldier`, the tactical roster or the "Tactical officer" title. `Command.lead` picks the senior force, then the nearest. `Apprehension.lead`, `Standoff.lead` and the standoff takedown (`tackle`, now among the senior force present) use it.
- Search and breach by force (`Enforcement.sweep`, the `Force` doctrine): the sweep records its force, calls, breaches and entry. Patrol (a searching tier-3 case in a building with no tactical team) sends the first two searchers to clear it in pairs after a knock-and-announce (5 s). They do not breach: a locked entrance marks the sweep done, sets `Incident.tacticalRequested` (dispatch then sends tactical below tier 4) and commits `TacticalRequested`. SWAT announces (1.5 s), breaches a locked entrance by ram, or "Shotgun breach!" when the team carries one, clears two to a room (the second at `sideOf`, the far side), keeps its last member on rear security (`room = "SECURITY"`) and breaches the locked interior doors it was kept out by, which the access review then reopens. The military gives no warning, uses a 2.5 s charge, clears at a run, and posts security when done. A senior team arriving takes over the sweep (`Military.assign` hands the first fire team the building once within 35 m of the entrance, and SWAT goes to the cordon). Breached doors stay unlocked (`Breach` event). `Duty.call` carries the force's clear call. Partner-held rooms are no longer reset or marked unavailable when one of the pair drops out.
- Stress checks (`CityChecksStress`): `twoIncidents` (dispatch split), `armedGroup` (three Family gunmen against one officer in a crowd) and `breachDoctrine` (patrol, then SWAT, then military on a locked shop). The fleeing-suspect check now uses a free officer each round and discounts unseen thefts. K04 cancels the grudge visit the K06 provocation can start.

- Witness reports in the city: `Brain.report` phones the department when the nearest officer is beyond `PHONE_REPORT` (25 m). The witness holds, says the call line, and after `PHONE_CALL` (8 s) reports through `Law.report(witness, m, lawman, byPhone)`, which skips the face-to-face distance and sight test. Before, a second simultaneous theft went unreported for minutes while witnesses walked to an officer.
- Union representation (GDD 4.9.2) before collective action: `FactionOps.union` sends the highest-ranked resident member with the `represent` permission to the employer (an EVENT duty to the counter). It presses every member claim through `Roles.represent(claim, by)` (now by any representative) and records `LaborDisputeRepresented` as settled, part settled or refused. A stoppage can only follow a representation that left claims open. `represented` and `disputeSince` are saved.
- Rest stances: `Rig` cycles six per person (weight shift, arms folded, hands behind the back, hands on the hips, hands in the pockets, phone glance with one hand).
- Resident wanted stars (`HudFragments`): 24/20/16 px by distance on a dark plate. Facial hair: the Full Goatee ring and Horseshoe sides stand 1-1.4 px from the face instead of 1.5-2 px. `clippingSheet` adds `010-beards-a/b` (the remaining eight presets, bareheaded).

- `dark.law.ShopTalk` (gamefixes: officers talk among themselves where the player can overhear). Every 2 s it looks for two officers at ease (no duty, hunt or fight) within 4.5 m of each other and within 14 m of the player, each pair at most once per 40 s. They trade a question and a reply 2.6 s apart about the newest discovered open incident. The reply comes from the strongest link's file only: confirmed stage ("We know who it is"), the witness's top garment, the casings' weapon, a person of interest, or nothing. No open case gives small talk. No event is committed (determinism unchanged).
- Military helmet (`Skin`): `HAT_HELMET` worn with the olive vest or olive service shirt paints an olive shell, a mottled cover, a dark band and strap buckles. The SWAT charcoal helmet with rails and mount is unchanged.
- Stress checks: `streetFight` (a fistfight is seen, called in and ended by an arrest, no gun drawn, both alive), `lifeSweep` (120 s of every loaded resident at 15:00; at most 2% stuck for 20 s or more with failing routes), `shopTalk`, and the active shooter now grades the crowd (at least 70% away or in cover 8 s after the first shot).

## Alpha 0.0.0.9 - Room for Improvement

Developer: Shadow

- Traced three AI failures to roster indexing during parallel emergencies, stalled navigation counting as arrival and crowd clearance depending on player visibility.

- Balanced military teams around existing assignments and reserved posts. Recall uses post height and requests an immediate rethink. Corrected service facing at the assigned point.
- Tracked SWAT room duties by owner. Interrupted work reopens and expired work stays unverified. The assembly timeout starts when the sweep starts. Completed teams rejoin the search.
- Separated crowd clearance from player warnings, retained the current visible witness during questioning and delayed the question until conversation range. Ordinary sight rejects rear observations even with a recent sample.

- Corrected the seven-day leisure indexing error, added local detours around staffed scenes and extended the weather goal to scheduled residents outside work and sleeping hours. Visitors retain the detour for 45 seconds. Patrol stays on duty.
- Protected standoff duties from pursuit reassignment. Avoided cancelling other task owners on release.
- Updated the runtime version label to Alpha 0.0.0.9.

- Added a standable observation point search for obstructed SWAT destinations. Require the correct floor and an unobstructed view at the destination. The incident record distinguishes visited and unavailable points. Added a remote recall and return reservation round trip to A47.

- Added an explicit treatment duty for EMS. A phone response can hand movement back to Recovery when the Medic locates a nearby patient. Routine scheduling and treatment now use the same navigation owner. The treatment test compares the saved quiet-call sequence before and after service, including when a previous quiet call has already advanced it.
- Shortened the retry interval after an empty crowd scan and reset movement paths and physics positions in the scene fixture. A successful crowd direction still retains the two-second interval.

- Added a 15-second follow-up for the speaker after a standoff. The existing halt dialogue requires conversational distance, visual contact and legal grounds. The follow-up yields to another assignment and clears on lost contact or scenario reset.

- Follow-up now reads the jurisdiction from a first-hand, reported, unsettled brandishing memory. Local Officers use ordinary halt dialogue. Visiting Officers request local assistance and never transfer or duplicate the liability. Added brandishing to the shared crime-memory classification.
- Urgent dispatch skips responders already handling another duty, hunt, investigation or aid task. A local assistance request filters the available patrol roster by the report jurisdiction.

- Kept the speaker assigned as the player holsters a weapon and measured the approach from the start of holstering.

- Added a dedicated Military return assignment. Persist the incident for each trip, read earlier return lists, reject assignments outside the roster and keep recall open through competing work.
- Added a bounded retry when a locked door becomes accessible during a search.
- Removed close-range sight shortcuts in officer recognition and drawn-item warnings. Gave residents time to finish social replies during ordinary activities.

- Kept residents facing the speaker briefly during ordinary exchanges. Shortened the shelf at the stockroom entrance.

- Corrected cumulative compliance checks, counted recruits separately, funded the ATM scenario and refreshed the physics pose used by the injury check.
- The visiting officer retries until a local unit accepts the incident or contact ends. Reused the same incident and released only the owned assignment.

- Distinguished temporary staff passage from sustained access. Kept interviews from taking assigned officers, limited contact updates to visible positions and required speaking range. Preserved faction history after testing. Added a shorter warm flash, finer sparks and four lighter smoke particles with shared drift. These final changes await runtime and visual verification. Full item conservation still needs a repeat run.


## Alpha 0.0.0.8 - Grave Matters

Developer: Hoodie

- Routed the conversation insult and compliment through the KLASP social model (`Social.insult`, `Social.compliment`). Insults escalate to provocation while the previous antagonism is within the heated window, use temperament responses and close the conversation. Compliments respond by temperament, are rebuffed at low regard and lose value when repeated within three minutes. Removed `Relations.insult`.
- Added `Gore.corpseHit`. Hitscan rounds (Firearms now ray-tests ragdolled bodies through `HitVolumes.ray`), projectiles, melee sweeps and blasts wound bodies, mark them with blood, push the ragdoll and sever parts on accumulated damage (1.0 limb, 1.4 head), a heavy slash or a close tear. Parts leave from the body's current position. `HitVolumes` is public.
- Added `Fx.explosion` (core flash, sooty fireball, ground shock ring, embers, debris tinted by the ground material, dust skirt, smoke column, scorch decal, distance-scaled camera shake) and a decaying blast point light in Gfx. Blast damage is applied at the height of the detonation, close survivors are knocked down through `Reactions.knockDown`, ownerless blasts use environmental damage and nearby bodies take `corpseHit`. Added `Explosives.detonate`.
- Set the downed recovery window to GDD's 30 seconds, extended to 240 seconds while a medic or the player's aid call is responding. Expired census residents die (`ResidentDied`); authored residents keep story protection and are hospitalised (`Recovery.protectedResident`). The clinic medic now responds after 2 seconds instead of 20.
- Added `dark.life.Remains`, a persistent body lifecycle: recording, reporting (resident sight with a 15-second call delay, active police scene, EMS call within 25 m), assignment of the nearest free medical responder, waiting up to 90 seconds for an active scene, bagging, carrying (or a stretcher fallback when a carry cannot be held), delivery to the hospital crematory and cremation. Bodies decay through four stages six game hours apart and are removed after one game day. Effects on the body are burned from the item ledger with a recorded event. Saved under `remains`; an interrupted collection resumes from the report.
- Added `Duty.Kind.RECOVER_BODY`; carried bodies are kept by NPCs on that duty. `Corpse.decay` darkens the body as it decomposes and is saved. `Gore.bodyGone` removes a collected body's evidence.
- Added a crematory room to the hospital layout with a `CREMATOR` furnishing (`Furnishings.crematory`).
- Added `Enforcement.confer`: the lead investigator and the boundary officer exchange state-derived lines (bodies, blood, statements, remaining task, EMS status) every 11-17 seconds. Replies are queued through `City.sceneReplies`.
- Added `Gore.severity` (bodies and their freshness, severed parts, blood, gunfire in the last 90 seconds via `Firearms.shotsNear`, decomposition). Civilians inspect minor blood, report bodies with confidence scaled by severity and flee scenes at 0.6 or above. Police widen the backup call to 60 m at 0.45 and 90 m at 0.75, including lawmen.
- Added the GANGSTER, FEMININE, SWAGGER and POSH gait styles and the creator's Walk choice (Regular is CIVILIAN). The walk is stored in the profile and the city save. Census locals choose walks from temperament and identity seed.
- Rebuilt `AtmScreen` as a period terminal: eight function keys with screen-printed labels, a keypad with Cancel, Clear and Enter for typed amounts, a card slot and a cash dispenser. All keys are reachable from keyboard navigation.
- NPC conversations no longer pause the world (`Hud.paused` pauses only for dialogs with no speaker and the pause menu), per GDD's rule that ordinary speech never pauses the simulation. This fixes the whole town freezing during a police inquiry. The speaker holds position facing the player for the length of the dialog (`Brain.addressed`) unless fighting, fleeing, hiding, held or fighting a fire.
- Restyled character skin painting after the building materials (`rpg.world.Textures`): per-texel hash grain replaced by smooth value noise, the warm/cool painter's light (`Skin.paint(int, float)`), a light pass over every body part (lit from above, cool toward the hem, deeper seams; the face front untouched) and cloth folds at elbow, knee and waist that skip bare skin.
- Added `dark.law.Forensics`: self-loading guns drop casings at the shooter (revolvers keep their brass; police discharges are marked and ignored), rounds that strike someone are recorded on them, and the investigation's "Inspect evidence" task sets the case's ammunition class from the victim's rounds and the casings within 25 m. Officers note any gun they see on the player (in hand, or a slung long gun) for ten minutes. An officer informed of an open case with a matching class walks over (`Duty.Kind.QUESTION`) once any gun warning is settled and opens a non-pausing conversation that states only what the case holds. Answers are committed (`PoliceQuestioned`); walking away or refusing strengthens only an existing link to the player, and a denial with no link counts as a weak alibi. Each case is raised at most once per four game hours. Saved under `forensics`.
- Assets from the queue: `ui.checkpoint` (task steps and completion via `Notices.post(text, sound)`), `ui.game_notification` (every INFO and CRITICAL notice; replaces the info chime and error tone there), the new `weaponpickup.wav`, and the `Customwaypoint` icon (atlas) drawn at native size for the player's own pin on the radar (16 px) and map (32 px); task waypoints keep the gold dot.
- Police standoffs (`dark.law.Standoff`, `Duty.Kind.STANDOFF`): aiming a drawn gun at an able officer starts a standoff instead of an immediate engagement. Officers in sight within 35 m join, draw (`PoliceArms.ready`), hold a STANDOFF duty that outranks the Brain's fight score (1.5 vs 0.9) and repeat orders every 3.5 s ("Last chance" in the final 3.5 s). Alone, the officer holds or steps back to 6 m; two or more take evenly spaced slots on a 6 m ring kept on the first officer's bearing. Aim released or the gun holstered for 1.2 s ends it (`complied`), after which the existing gunpoint/halt/arrest flow takes over. With 2+ officers, from 6 s the officer furthest behind the player's facing closes to tackle: from behind or the side, or when not covered (seeded 50%), it disarms (`Loadout.knockedFromHand`), knocks the player down and arrests after 2.5 s; otherwise 8 s of baton (PoliceArms gives the subduer the nightstick) before returning to the ring. Deadline 10 s alone, 20 s with others, halved if raised again within 30 s of complying; then every officer engages. A shot from the player ends it as a shooting at once. `PoliceArms` no longer engages on `aimedAt` alone. Check `standoffs`.
- Pawn appraisal (`dark.econ.Pawn`, GDD 4.6.6) at the store counter (manager/employee dialog: "Would you look at something I'm selling?", "What used goods do you have?"). Condition 0-100 from `ItemStack.wear` (100 without wear). Offer R(ref x cond/100 x 0.60), resale R(ref x cond/100 x 0.85), minimum $1, none at condition 0. Refused: firearms, ammunition, explosives, market commodities, quest/natural items, stolen or other-owned items, filled containers. Quotes are snapshots per stack for one world hour (not rerolled). Purchase from the player: store till account pays via `Money.pay` to the chosen Pocket/Checking route, not earned income, not taxed; refused if the till cannot fund it or the route has no room. Finite used shelf (24 lines), sold with `Money.retail` (3% tax), wear preserved. Shelf and counters saved. Check `pawnAppraisal`.
- Items: `CityItems.def` now applies the city's value, colour and description when its id already exists in the inherited table (only `knife` collided: it kept the crafting knife's $3 value and "For crafting." text).
- Phone: rows that show people are taller (64 px at scale) with larger heads on a lighter backing; the person page header is larger with 15 px text; grievance times use the world clock format (`WorldState.clockText(double)`), matching outcomes.
- Faction operations (`dark.role.FactionOps`, GDD 4.9.2): one consequential Family operation per world hour, in order skirmish, recruitment, supply. Recruitment asks one compatible civilian of a suitable temperament per day (seeded willingness, refusals recorded), enrols at rank 0 and arms them; capped at 12 members. Supply is a $120 ledger payment to the supplier only while the treasury stays above a $500 reserve. A skirmish needs an independent-held district off its 3-day cooldown, an independent operator posted there, three free non-protected members beyond the leader and two kept members, and the day's budget (one per world day). Within 120 m of the player it is fought live (provoked crews, 90 s limit, a death spends the day's one autonomous fatality); otherwise it is settled by crew-size odds with an injury and no death. A win moves the district's control record (`control` data: Downtown Family-held at start). Control applies an 8% premium to dealers working the other side's district (`Market.mid`) and marks the district hot for a day; it never touches property or accounts. Control, budgets, counters, the ask log and the operations log are saved. Police patrols (`Brain.nextPatrol`) detour from a quiet point to the next point of their round inside a hot district.
- Adversary System (`dark.social.Adversaries`, GDD 4.12): first-hand negative dealings (`Relations.nudge` with a direct reason, being the victim of a remembered crime, being downed by the player) become grievances; hearsay does not. Standings follow GDD 5.4 (Disliked <= -0.10, Rival <= -0.25, Enemy <= -0.60; `Relations.Kind` gains DISLIKED and ENEMY). An event-driven director (evaluates on committed events and world-hour boundaries) queues families RECOGNITION, ESCALATION, CONFRONTATION, AMBUSH, RECONCILIATION and RETURN, scores .40 significance + .25 relevance + .20 opportunity + .15 variety, and enforces one active encounter, 180 active seconds global, 6 world hours per actor, 3 per family, 4 per world day, queue 24 (a full queue admits only a better-scored request), 24-hour expiry and a 2-hour no-progress reservation limit. Returns need medical recovery and 24 hours after defeat, 7 days and a new grievance between returns, and one per world day. Adversaries walk to the player on a `Duty.Kind.ADVERSARY` (no teleport); encounters open a non-pausing dialog (apologise once per grievance, back off, walk away; truce accept/refuse); force only from an Enemy with a temper. Earned titles, scars (`Appearance.scars`, painted on the face, part of the figure key) and the player's knowledge (known, scars seen, last seen place and time, outcomes) are saved. The approach targets a point at arm's length on the adversary's side of the player (`Adversaries.armsLength`), not the player's own position, which routing treated as unreachable. Named per GDD 4.12 (Adversary System); events `AdversaryGrievance`/`AdversaryEncounter`; save key `adversaries` (older `rivalries` saves still load). The GDD 5.4 standing label Rival is unchanged.
- Phone: Contacts gains an Adversaries list and a file per adversary; rows and pages can carry a person (`Row.face`, `View.face`) rendered with the native head portrait (`Gfx.portrait` now takes any actor and has a still variant for lists). Contacts, message threads, adversary rows, contact pages and the new "My card" show real heads.
- Mafia arms: every resident Mafia member is issued a pistol with spare boxes at fixture time and on joining (`Roles.armMember`, `PoliceArms.arm`); `PoliceArms.readyMember` draws it against a lethal threat or whoever hurt them in the last 15 s and holsters it otherwise.
- Apartment 3A (`unit_e`): a third-floor studio at the DevCity Apartments, reached by a new second flight of stairs from the first-floor landing, let at $100 per 7 days (`property.rents`; units now carry their own rent and cycle).
- Property titles (GDD 4.6.6): `Leases.Unit` gains owner, acquisition time, fixed price and lot class (`property.titles`: `unit_d` $2,500 standard residence, `commercial` $5,000 standard commercial). `Leases.buy` settles from Checking only, tax-exempt, to the landlord; the owner occupies on title (no rent), may set the safehouse, furnish and invite roommates. `Leases.sell` returns the title at the same price; possessions go to reclaim storage. The storefront remains leasable.
- Bills (`dark.property.Bills`): one invoice per owned lot per 7-day period from acquisition, itemised by the GDD lot-class table (`property.lotClasses`) with payees per component (new `biz:utility` account, the treasury, the landlord). Notices a day before, at due and at the end of the one-day grace (overdue flag; no fee, shut-off or eviction). Invoices keep accruing, survive sale and are saved. Payment is at the property manager, the lot's whole outstanding total from Pocket Cash or Checking, all-or-nothing, with one receipt event.
- Finances list Bills per owned lot and an estimated net worth (cash, Checking, Savings, title prices, less Bills and fines owed).
- County Sheriff's Office (GDD 4.19.8.1.1): the former state reserve roster is now the Sheriff (rank 5), Undersheriff (rank 4) and two Deputies (rank 2), its own Law Enforcement agency record (`sheriff`) based at the DevTown station. The office commits only at five or six stars: living, able, non-suspect posts less those kept for essential county services (two for a five-post office, otherwise one), capped at `enforcement.sheriff.cap` (3). The Sheriff leads in person and takes incident command (`Enforcement.command`, `SheriffCommand` commit, radio line); the Undersheriff deploys as acting commander only when the Sheriff cannot. Below five stars, command is released and no pursuit assignments are made.
- Cover corner transitions (`Cover.swing`): pushing against an end for 0.3 s moves the record to the adjacent face, preferring an inside corner (a wall crossing the standing line, whose reach is measured to the crossing wall) over the outside of the end block; the camera turns by the same angle over about a third of a second. `CoverCorner` commits, `corners` counter.
- Visitor pinning counts a relationship only with direct dealings (`Relations.dealtWith`; hearsay regard from known crimes does not count). Older saves treat any existing regard as a dealing. `Population.involvement` reports the reason.
- Greeted residents on a town errand (`Goal.CITY`) now stop and face the player like those idling or working (`Brain.addressed`).
- Test reset (`CityChecks004.settleScenes`): earlier sections' incidents, perimeters, bodies, evidence, police hunts, body-recovery duties and carries are settled before each section, now that the downed die and scenes persist.
- Removed the unused `rpg.world.BuildingKit` (the fantasy map's wall builder).
- Added `CityChecks008`: insults, the downed window, corpse damage, grenade on bodies, decomposition, EMS collection to cremation, scene conference, ATM terminal, scene severity, conversations keeping the world running and people-against-buildings review shots (40 checks).

## Alpha 0.0.0.7 - Change of a Dress

Developer: Shadow

- Routed officer snacks through the timed eating interaction. The last bite consumes the inventory item. Added a one-time grant for existing saves.
- Corrected phone teardown during forced screen closure so later counter interactions use the shop UI.
- Added olive service uniforms and activated base personnel together when the player approaches.
- Corrected the service roster to 32 Privates, 10 Corporals, five Sergeants, two Captains and one General.
- Added a strawberry donut for $2 at the diner and General Store. A finished serving restores one health point and reduces hunger by 18 percentage points. Issued two per sworn officer and applied configurable officer food and drink discounts before tax at participating venues.
- Added five quiet-call closing lines per service with a saved rotation.
- Added a 50-post Military Base on the eastern edge of DevMap and tied emergency assignments to the shared six-star response. Preserved 15 positions for ordinary duties and capped dispatch at 35.
- Added Police and EMS calls through Emergency Services. Dispatch records the dial location and routes an available responder there. Unanswered calls create no incident.
- Added restoration of dynamic pedestrian identities before loading saved health, equipment and memories.
- Added a 500-NPC DevMap census with persistent identities, wallets and a separate active street population.
- Assigned investigators to reported scenes. Bystanders walk to accessible ground outside the boundary. A new witnessed obstruction case requires three warnings and time to leave.
- Fixed stale critical messages obscuring newer incident warnings.
- Synchronized the drawer and cash pickup with hand contact. Door, ATM and panel gestures follow each fixture.
- Revalidated cover after terrain edits and preserved slide progress along connected walls.
- Stabilized the conversation panel width and separated action labels from refusal reasons.
- Changed outdoor lamp glass with daylight, removed duplicate bars from the poles and added stocked end displays. Released the temporary box lists after uploading meshes.
- Rebuilt street elevations around the original openings. Added window reveals, metal rails, entrance canopies, parapet caps and striped awnings. Revised brick, glazing, plaster, paving, concrete, road markings and vegetation.
- Refined hairlines, eye placement, ears and nose profiles for residents and the player. Reshaped the pompadour and hoodie, and detailed polo pockets and T-shirt seams.

- Added cover status with the configured binding and a persistent flag that distinguishes accepted introductions from attempts. Older social histories keep their greeting counts.
- Kept individual drawer values during loading, divided opening floats into variable cash amounts and tested five successive interactions without a simulation tick.
- Aligned the sleeping body with mattress height and added bed frame panels, blanket bands and pillow seams. Recorded two overhead comparisons and verified 31 access positions.
- Applied the city interface palette to the pause card. Replaced obsolete launcher documentation with current controls.
- Checked the destination footprint, route, crowd occupancy and arrival distance before committing a stroll. Added shorter local alternatives and kept test observations when a visitor leaves the city.
- Used the speaker's knowledge in reports and inquiries. Civilian recognition alone no longer supplies the player's name. Officers use confirmed identities.

- Fixed short cover taps lost between input polls and immediate detachment on sprint entry. Prevented cover approaches from requesting an automatic vault. Added injected input checks and optional seeded resident sampling.
- Reworked the checkout keyboard, scanner, printer and two-sided readout. Added borders to individual cash bundles and lettering to ATM screens.

- Added front and rear catalog views for 48 outfit and body combinations. Revised the street lantern housing, ATM card reader clearance and 64-pixel icon cells.
- KLASP now revalidates the displayed target and action at input time, refreshes on aim changes and clears interactions under modal screens. Added zero-star and two-star transition checks.
- Reserved space for wanted identifiers throughout their fade. Hid minimap and location during dialogue and suppressed the previous prompt while a screen owns input.

- Adjusted the daylight grade, concrete paving, crosswalk wear and glass reflections. Revised charcoal suiting, lapels, underlayers and raised hair geometry. Unified mask, eyelid, crown and facial hair visibility in portraits and the world. Added under-cap joins and varied long locks.
- Bound general-store drawer access to the mounted model using camera projection, eye visibility and reach. The drawer tracks five $1,000 compartments backed by business funds. Pocket sales replenish the drawer. A successful grab transfers up to the remaining pocket capacity, records theft and removes the corresponding amount. Drawer contents and open state serialize with the store. Physical lot provenance across subsequent spending is still outstanding.
- Added independent eased balance transitions for cash and checking, retargeting during transactions and fading signed changes.
- Expanded the wheel to seven sectors with carried melee and throwable selection, scrolling and unarmed. Preserved four firearm positions in the loadout and removed unused level tags from the HUD.
- Added givephone for Pane, Kore and Aurora with model completion, activation and normal device ownership. Invalid models leave ownership unchanged.
- Added tools for material inspection, appearance round trips, drawer limits and balance timing.
- Fixed the reuse of stale body meshes across outfit changes. Matched shirt sleeves, collars, hems, pockets, denim and shoes to catalog garments. Revised fitted waist geometry, hip spacing, toe profiles and hairlines.
- Added raised entrance signs derived from the building name and orientation. Moved street lights away from door approaches. Updated shelf labels, terminal controls and the ATM capture.
- The first installed package passed 734/734 aggregate checks. The subsequent wardrobe and street build passed 75/75 focused checks.

### Population
- Kept the ambient visitor population active: locals, tourists and vagrants are allocated to weighted pedestrian zones, arrive and leave outside the player's view, and are promoted to persistent residents when involved in consequential events.
- Shortened routine activity beats and the no-progress timeout so residents choose another beat sooner when navigation cannot reach a target.
- Blocked strolls now clear their route and choose another target. Residents abandon an unreachable optional meal stop after eight seconds without progress and return to their routine instead of remaining on the same route.

### Law and recovery
- Pursuit deaths now use whether an authorized pursuit targeted the player at the lethal moment, regardless of who delivered the final blow. This preserves hospital recovery for deaths without active pursuit and permits recapture when active pursuit grounds exist.
- A pursuit recapture now books through the ordinary arrest system, then places the player in the hospital's guarded recovery room and transfers them back to the cell after the recovery interval.
- Releasing custody now clears any remaining guarded hospital timer, preventing a free resident from being moved back into an empty cell after release.
- Police weapon warnings now consider nearby peripheral line of sight as well as cached awareness and can interrupt a provisional combat goal. The first visible warning and callout happen in the same weapon-draw scenario.
- Tactical response now deploys the full five-person team from the nearest department, matching the GDD roster and response requirement.

### Art and presentation
- Built a dedicated early-2000s ATM model with a seamed cabinet, recessed phosphor display, side selection keys, card reader, color-coded keypad, receipt slot and cash shutter rather than reusing a generic display cabinet.
- Replaced the ATM's plain dialogue list with a custom period terminal screen: a readable account summary, deposit and withdrawal flow, both savings directions, preset keypad amounts, waiting-payment collection and a card-eject close action. Transactions still use the existing ledger and account limit checks.
- Rotated both ATM fixtures so the front panel faces the public approach and checkout side rather than the planter or wall.
- Replaced the general store's bare counter silhouette with a timber checkout and raised till, customer display, keypad, scanner window, receipt slot and lockable cash drawer.
- Added a restrained bounced-light fill under roofs so merchandise, counters and people retain shape in the store's shadow while lamps still define their own pools.
- The world texture atlas uses 64 x 64 texels per material layer. This patch improves the service prop models; the complete art library has not yet had a 9/10 review or full replacement pass.
- Reviewed the 64 x 64 hand-painted world atlas in the refreshed in-game plaza and interior references; retained its established broad stone, wood and foliage reads while the new service props use matching warm, restrained material colors.

### Technical changes
- Set the game version to Alpha 0.0.0.7.
- Removed temporary diagnostic output from the Alpha 0.0.0.6 holster acceptance check.
- Updated the resident idle acceptance scenario to report the actual stationary interval; final `CITY_ONLY=all004` passed 170/170, with an 86-second maximum against the 95-second limit. All five heavy melee attacks landed in that run.
- Final legacy, city-tour and interior checks passed 121/121 after the resident AI changes. The tour refreshed the live ATM (`city-02c-atm-interface.png`) and checkout (`city-20b-store-checkout.png`) references; the checkout framing still needs a clearer unobstructed closeup.
- `installDist` completed successfully and produced the Windows playtest build in `game/build/install/darkproject/`. It has not been interactively launched yet.

## Alpha 0.0.0.6 - Time Served

Developer: Hoodie

A bug-fix pass over the gamefixes.md list, focused on law, custody, combat and AI.

### Law and custody
- `Enforcement.named(who)` reports whether the police know a person by name: an enforceable warrant, or a non-cleared link at CONFIRMED or above in any incident. `closeUnidentified` now posts "They never put a name to it" only when `named` is false, so a closed case no longer claims the player is unknown while a warrant stands.
- Search barks (`Brain.searchBark`) and witness questioning (`Brain.askAround`) use the sought person's name only when the searcher knows it. Officers use `Enforcement.named`, civilians never name the player, and NPC targets are still named. An unidentified suspect is now "whoever you are" or "anyone suspicious".
- `Enforcement.released` (sentence served) now clears the player's link in every incident, zeroes the incident stars and contact, resolves incidents with no live links and ends their perimeters, sets the heat of each incident's district to zero, resets officer awareness and drops hunts aimed at the released person. Outstanding warrants with unsettled obligations stay on the books.
- `Recovery.playerDied` records a pursuit death only when the last attacker was law enforcement (`Npc.watch()`). A fugitive killed by anyone else (a civilian, a gang member, a fall) now recovers at the hospital or safehouse instead of being recaptured.
- Custody no longer shields a prisoner who attacks: `Law.custodyViolence` records the time of a blow struck from custody and `Law.shielded(a)` stays false for `law.custodySelfDefence` (30 s) after it. `CombatSystem.resolve` and the AI's target selection in `AiSystem` (recent attacker, standing down, retaliation, defend-others) now use `shielded` instead of `inCustody`, so guards fight back in self defence.

### Commerce
- `Services.robbedAt` records each till robbery. `Services.buy`, the single purchase path for counters and gun stores, refuses the robber for 24 in-game hours afterwards, and refuses any sale while a gun is drawn.

### Combat and weapons
- Holster key: when the hands hold a melee weapon, `Loadout.unwield` moves it (and any off-hand item) from the equipment slot into the inventory grid (GDD 3.2), leaving relaxed bare fists. It drops the item at the player's feet if the pack is full and commits `MeleeStowed`.
- `Loadout.draw` now stows the off-hand item into the pack when a gun is drawn, so a dual-wielded melee weapon no longer stays in the off hand and fights the aim input.
- `Firearms.round` now ray-tests breakables (crates, boxes, barrels, signs) before furniture and bodies. A round strikes the voxel it meets with pierce damage and push (heavier for long guns), shows chips and a sound, and passes on through anything it bursts. New counter `Firearms.breakableHits`.
- Gunshot audio: `Sfx.weight` reshapes every shot bank as it loads. It adds a 160 Hz low shelf, parallel compression (1.5 ms attack and 180 ms release follower, wet gain up to 10x blended at 0.55) and tanh saturation, then restores the original peak. Measured on pistol_0, the 100-900 ms body is 3-7x louder relative to the crack and the tail runs longer. Only the CC0 recordings are processed; nothing is synthesized.

### Animation and rendering
- `Rig`: while the phone is up, the head's yaw and pitch toward the camera blend out by `phoneUp`, so the head stays on the screen.
- `Gfx.sleeping`: residents who share a home now sleep in its bed. The bed's owner lies on one half and the others on the other half of a double bed, so nobody sleeps standing beside it any more.

### Interface
- Removed the RPG combat and total levels from the pause card, the level tags over focused NPCs and the target frame (including the boss icon). Residents show their job title instead.
- Dialogue: helper orders (follow, keep watch, stand down, deliver) and apartment and storefront leases now confirm what happened instead of closing silently.

### Tests
- New `CityChecks006` suite (`CITY_ONLY=all006`): `meleeHolster` and `robberyNoSale`. It also runs as part of the full acceptance suite.

### Fixed bugs
- AE-00065 - Closed cases said the police never put a name to it even with warrants issued
- AE-00066 - Searchers called out the player's name without having identified them
- AE-00067 - Wanted level and Heat were not reset on release from custody
- AE-00068 - Food could still be bought while robbing a store
- AE-00069 - RPG combat levels showed in the pause menu and over people
- AE-00070 - Dying to non-law enforcement as a fugitive put the player back in jail
- AE-00071 - Guards did not fight back against a prisoner who attacked them
- AE-00072 - Melee weapons could not be put away
- AE-00073 - An off-hand weapon stayed equipped when a gun was drawn, breaking aiming
- AE-00074 - The player's head followed the camera with the phone out
- AE-00075 - Residents sharing a home slept standing beside the bed
- AE-00076 - Bullets did not damage crates and boxes that fists could break
- AE-00077 - Gunshots sounded thin and cut short
- AE-00078 - Helper orders and lease options gave no response

### Version
- `Main.VERSION` is Alpha 0.0.0.6.

## Alpha 0.0.0.5 - Family Business

Developer: Hoodie

### HUD and KLASP
- The wanted stars sit at the top right corner with the police identifiers beneath them (face, clothing slots, mask, eyewear, accomplice, surveillance); the equipped weapon and ammunition moved to the bottom right, clear of the KLASP prompt column.
- `Hud.modal()` reports any modal view (scenes other than the world, windows, dialogue, menus, the radial, settings, the console, picking). While one is open `Klasp.update` clears its targets and direct actions and suspends itself; on close it rescans and revalidates the target before offering anything (GDD 3.1.7). The Glyphs and Prompts fragments are inactive under a modal, and glyphs are hidden while a gun is aimed (`cs.aim >= 0.2`).
- `KeyGlyphs` keeps the `Ui2D` its texture cache was built for and clears the cache if it changes, so a stale atlas can no longer draw the ammunition counter where a glyph belongs.

### Looting
- `Windows.ContainerWin` presents each container by what it is (`Windows.Look`): a searched body, picked pockets, a crate, a shelf, a cash drawer or generic storage. Each has its own accent band, a drawn mark and a backdrop behind the grid (planks, shelf boards across each row, a drawer tray, dark cloth). The look is chosen from the container type, then from keywords in its definition and name.
- The inventory frame beside a container is always titled "Inventory"; the container's own name is shown in its window, so long names no longer collide with the close hint.

### Death, custody and escape
- `Recovery.playerDied` snapshots whether the player was being pursued at the moment of death; the recovery uses that snapshot, so a death at police hands goes through the death sequence and then into custody (it previously read the state after the presentation had cleared it).
- Death presentation: the HUD hides at once, the camera orbits the body from the shoulder camera's angle and ignores a killer more than 12 m away, and "DEAD" is drawn at 30% of the screen height.
- (GDD 4.1.5) A fugitive who dies with no active pursuit recovers at the hospital or safehouse with fugitive status and the sentence intact and no recapture; dying under an active pursuit is a recapture. `Enforcement.devWanted` re-links the player to the case it raises so the pursuit is real.
- Police contact at close range now honours the console's `ai_ignore_player` like every other sight check.
- Identity confirmation requires the face only when the offender was masked at the incident; an unmasked offender is confirmed by corroborating reports as before.
- Breakouts end in fugitive status instead of a return to the cell; developer custody helpers `CityLaw.devCustody` and `devEscape`, `Enforcement.devWanted` and `devHeat`.
- New console commands: `wanted`, `clearwanted`, `heat`, `jail`, `prison`, `release`, `escape`, `pardon`, `money`, `needs`, `police`, `population`.

### Police response
- Officers respond in person to alarms, searches use a cordon of posts and searchers around the last known position, and SWAT sweeps clear buildings room by room. Each behaviour is covered by the 005 acceptance sections (alarm response, search cordon, SWAT sweep).

### SWAT teams
- The tactical roster is now two five-member teams, one per station: DevCity (tactical1-5, `police:duty`) and DevTown (tactical6-10, `townpolice:duty`), each with carbines, SWAT issue and the SWAT gait, and registered with Law Enforcement.
- The dispatcher sends the team of the station whose member is nearest the incident at four and five stars, and both teams at six; the building sweep runs with the deployed team. Covered by the new `swatTeams` acceptance section.

### Characters and appearance (GDD 1.2.1.2)
- `HairMeshes` rebuilt for exactly the GDD's 15 hairstyles and 15 facial hair styles, plus Bald and Clean Shaven. The Fade is painted as a gradient on the sides and back (`Skin`), and the 5 O'Clock Shadow as stubble.
- `Appearance.HAIRSTYLE_NAMES`, `BEARD_NAMES` and `hairName()`. Saves with 22 or fewer appearance entries are remapped through `LEGACY_HAIR` and `LEGACY_BEARD` to the nearest new style.
- Mask slot: `Appearance.mask` and `maskColor` (array length 23), the balaclava (ribbed wool with an eye slit; hides the hair and beard) and the bandana (lower face, print and knot; hides the beard). `Wardrobe.SLOTS` gains `mask`; the Balaclava ($18) and Bandana ($8) are stocked at Clothing & Salon. A witness cannot record the face of a masked suspect.
- Salon prices cover all 16 hairstyles.

### Firearms
- Weapon selector drop (GDD 3.1.3.1): the `DROP` key (G) on a hovered gun in the radial drops that same instance, drawing it first if it is stowed. `Loadout.Dropped` records the marker, `CityRadar` shows it (new amber icon), a gun locker reclaims it on opening (`Loadout.reclaim`), and the list is saved.
- Gun rig: `ItemDef.gunGrip` and `gunAction` (pistol magazine, cylinder, long magazine, shells, bolt, belt). Handguns are carried one-handed and aimed two-handed with the support hand cupping the grip. Reloads run on their own clock (`Actor.gunReloadStart`, `gunReloadTime`, `gunReloadBeat`), with keyframes for each mechanism (`Rig.reloadHand`) and a pouch on the belt. `Firearms.interruptReload` resets the clock.
- The phone is held up in front of the face with the head bowed to it.
- Gunshot recordings reworked from the library's own takes: a 180 Hz low shelf plus the low end of the Springfield 1917 report layered from the onset under each handgun, SMG, shotgun, carbine and rifle shot, following the shot's own decay, then gently saturated and normalised (credited in sounds/CREDITS.txt). The random pitch spread on gunshots is narrowed to 0.95–1.01 so a shot is never pitched up thin.

### Rendering
- `Gfx.steadyShadows`: the renderer gives its shadows to the nearest lights that ask for one. The lights that cast a shadow last frame now keep it until another light is more than 6 m nearer, and only as many lights as the quality preset can shadow ask for one. This removes the shadow flicker on figures when two lamps were nearly equidistant. The street lamps' request radius widens from 24 m to 30 m so the hold, not the edge, decides.
- `Rpg.reviewCam` overrides the camera and hides the HUD, for review shots.

### Destruction and collision
- `Breakables`: a chipped breakable's rigid body is refitted to the bounds of its remaining voxels (`bounds`, `offset`, `half`, `refit`). Face planes holding only a few stray voxels are peeled off, and mass scales with integrity. The renderer and the pose sync account for the body's offset from the model's centre.
- `Wreckage.reshape`: a damaged furniture piece's cells are recomputed from the parts still standing. A cell its remaining parts fill by less than 0.015 m³ opens, and saves with lost parts are reshaped on load. `restore` and `restoreAll` put every cell back.

### The Italian Mafia (GDD 2.4.10)
- The DevMap fixture registers ten Family members across every rank: Don Vito (Boss), an Underboss, two Capos, three Soldiers (including Sal Russo) and three Associates. Each is a resident with a post, schedule, temperament and starting funds. The leadership is dressed in the store's pinstripe garments.
- The Social Club is partitioned (GDD 2.5 facility table) into the public bar room, a private meeting room, the office (locked) and a storeroom (locked), with new posts for the meeting room, card table and storeroom.
- Core logic no longer names the leader: the Mafia entry refusal and Sal's introduction are generic, and task labels read "Don Vito".

### Ambient population (GDD 2.4.9)
- New `dark.ai.Population`. It evaluates every 5 active seconds and builds pedestrian zones from each place's use (commercial 3, civic 2, residential 1, restricted 0; capacities 2 to 6). The target is 30 between 08:00 and 20:00 and 15 otherwise, clamped to the zones' capacity and to 50, split 18 : 9 : 3 between locals, tourists and vagrants and over zones by largest remainder with stable ID ties.
- At most two arrivals or departures per evaluation. Arrivals use navigable anchors outside the camera's view, outside 30 m and away from open incident scenes, otherwise deferred with a reason code; departures happen only out of sight.
- Visitors are ordinary NPCs with a seeded identity, everyday clothing for their category, one declared pocket-money grant from `ext:visitors`, and a visiting routine (`Routine.visitor`, `CityLife.visit`). They are pinned (promoted out of the quota) when hurt, downed, attacked, regarded by or regarding the player, or named in an incident as victim, suspect, link or report source.
- Departures archive the identity and its accounts. Records, positions and counters are saved; no faction personnel are ever created.

### Locomotion (GDD locomotion sets)
- `Gait.Style` (civilian, police, SWAT, thug, clerk, tourist, vagrant) shapes the trunk lean, head carriage, arm swing and elbow, hip sway, shoulder counter-turn, arm spread and knee bend over the shared stride clock (footfall timing is unchanged). The style is strongest at a walk and eases out into a run.
- Each person gets a ±10% individual spread, and `Actor.weary` (from fatigue) adds a heavier carriage.
- Residents are assigned a style by their work (`Residents.style`) and visitors by category.

### Cleanup
- Removed the quest engine (`rpg.quest`) and the encounter system (`rpg.encounter`) and every hook into them (dialogue, items, saves, the brain's ENCOUNTER goal, threat selection, the console). The benchmark's crowd now uses `AiSystem.spawnFighter`.
- The console's `animals` command, horse setup, fish spawning and fish slaying are removed; `spawn`, `spawnlist`, `remove` and `slay` deal with people and items only.

### Tests
- New CityChecks005 sections: hudLayout, policeDeath, breakout, alarmResponse, searchCordon, swatSweep, hairCatalog, maskSlot, gunHandling, selectorDrop, lootScreens, wreckCollision, mafiaRoster, population and gaitStyles. They run in the default suite after the 004 sections.

### Version
- `Main.VERSION` is Alpha 0.0.0.5.

## Alpha 0.0.0.4 - Hands Where I Can See Them

Developer: Hoodie

### KLASP interaction (GDD)
- New `dark.klasp.Klasp`: every interaction in the city goes through one system. Holding aim with nothing drawn locks onto the resident in view without drawing a weapon; the prompt offers Greet and Antagonize, which become Talk and Provoke once used, with Defuse offered to an annoyed resident. Conversations open only through Talk while locked on.
- Doors, fixtures, the CCTV footage computer and alarm panels show a direct prompt without aim; a loose item in reach shows a pickup glyph and is taken with one key. Nothing is offered or taken through glass.
- The attack button while locked on draws the last gun without firing on the same press; with the gun out the aim button is the gun's again and Threaten is offered.
- A greeted resident turns to the speaker and holds still while addressed (`Brain.addressed`), instead of walking on mid-conversation.

### Police and weapons
- Officers are issued real items at fixture time: a nightstick and a service pistol for every patrol officer, a pump shotgun as well for the sergeant, carbines for the tactical team and a nightstick only for prison staff. Ammunition boxes are carried and reloads draw from them.
- `dark.ai.PoliceArms`: escalation follows the threat, not the stars. The baton stays in hand against an unarmed suspect; a gun shown brings out the pistol (the shotgun for the sergeant); the gun goes back once the threat is gone.
- `dark.law.ArmsWatch`: an officer who sees a drawn weapon orders it put away, gives a last warning, then calls the offence (one star). A gun pointed at an officer is called at once and answered with fire. Putting the weapon away settles it, acknowledged aloud. The warning officer keeps the player under watch (`ArmsWatch.seen`) instead of walking off mid-warning.
- An armed suspect is no longer handed a ticket: an officer reaching someone with a gun out draws and holds them at gunpoint, ordering the weapon down, and only reads out the charges once it is put away (`Brain` pursuit, `PoliceArms.firedRecently`).
- Watching a drawn weapon outranks an officer's own needs (WATCH at 0.9 while the weapon is out), so an officer no longer walks off for lunch in the middle of a warning.
- An officer's own sighting is now reported to the department whose ground it is, so a DevTown officer in DevCity calls it in (`Law.crime`, `Law.report`).
- The person an offence is done to, with the culprit in sight, always counts as a witness.
- A settled case now ends its sprees, so a new offence after it opens a new case instead of joining the closed one.
- Guards and lawmen may now walk their own department's patrol round across a jurisdiction border (`ZonePolicy.onRound`).

### Combat
- A shotgun charge is one blow: when one pellet kills, the rest of the same charge landing that instant count as part of the killing blow, so a point-blank shot to the head takes the head even if a neck pellet registered first (`Gore.Wounds.chargeKilledAt`).
- Melee weapons (GDD 3.3.2.2): knife, nightstick, pool cue, bat and axe each have their own style, timing, combo pattern and impact. The knife slashes twice and then stabs, the cue jabs twice and then sweeps, the bat and baton swing forehand and backhand. A heavy bat swing takes far longer than a knife stab, the bat rings on impact, and a pool cue can snap on a hard blow.
- Melee soft lock: a blow thrown at someone close in front squares the body up to them during the windup (`PlayerController.meleeMark`), instead of turning toward the shoulder camera's far crosshair point.
- Holster and fists: the holster key and an empty selector slot leave bare fists; number keys are the hotbar and never a gun.
- Reloads: a holstered gun cannot be reloaded; holstering mid-reload moves no rounds; reload sounds match the mechanism (bolt, lever, pump) and stop when the gun is ready.
- Cover: contextual cover against any one- or two-high block or wall, on Left Alt. Aimed and blind fire over low cover, leaning round a pillar or a wall's end, sliding along a wall. Aim from cover now resolves against bodies on the camera's line (`Firearms.fire`), fixing rounds passing beside a near target because the muzzle sits beside the camera.
- Gore: overwhelming force (a point-blank shotgun blast, an explosion) destroys a part outright instead of detaching it; a charge that only just kills still takes it off whole.
- Breakable furniture breaks into pieces sized to the furniture, so store shelves no longer drop oversized objects.

### Uniforms and armour (GDD)
- Every uniform is made of separate garments. New: the tactical kit (tactical shirt, cargo trousers, boots, helmet, ballistic vest with "SWAT" lettering), the DevTown police uniform with its own cap, and a pinstripe suit sold as four items (dress shirt, jacket, trousers, oxfords).
- New `outer` garment slot (`Appearance.outer`, `Wardrobe.SLOTS`): jackets and vests are drawn over the top on the figure's outer shell (`Skin.outer`).
- Body armour is now the worn ballistic vest itself: `Loadout.armor()` reads the vest's condition, which is saved, wears down per hit, and when shot through stops nothing. A vest can be taken from a downed officer and worn.

### Organisations (GDD 2.2)
- The joinable organisations are now exactly three, as the GDD sets out: Law Enforcement, the Union and the Italian Mafia. The street gang (`CRIMINALS`) and the Yakuza are retired; `Roles.Role.parse` drops their saved records. Independent crime stays a job (contract work), never a membership.
- Ladders: Law Enforcement Cadet, Officer, Sergeant, Lieutenant, Chief of Police; Union Member, Shop Steward, Business Agent, Vice President, Union President; Associate, Soldier, Capo, Underboss, Boss. Each has an entry task, a repeatable duty and four promotion missions (`union_support`, `union_duty`, `union_milestone2`..`5`).
- Compatibility (2.2.3): Law Enforcement excludes the Union, the Mafia and contract work; the Union and the Mafia may be held together, but `noJointExecutive` refuses an executive post (tier 4 and up, `Roles.EXECUTIVE`) in both. Promotions, succession and recruiting all check it and say why.
- The Union wage (2.2.5, F03): an active, unsuspended member earns 5% more gross on legitimate work (`Roles.unionGross`), funded by the employer and committed as `UnionWageAdjustment`. It applies to duties and civilian work paid through `Tasks.pay`, NPC shifts (`CityLife.payShift`) and store wages (`Stores.dayWages`); Mafia assignments and illicit contracts never get it. Rank does not stack it. Work split by a suspension or reinstatement keeps each part's eligibility (`unionChangedAt`, saved). No dues are taken.
- Headquarters: the import office became the Union Hall (`DevCity.unionHall`: reception desk, notice board, meeting tables, the President's office behind a members-only door); the court's garage became the Social Club (`clubhouse`: bar, card table, office desk). The Mafia keeps its restaurant affiliation and holds no territory; its Boss sets a local priority marker (`claimTerritory`, permission `territory`).
- Services: the Family's books moved to `clubhouse/Office desk`, the card table is the Family's business table (priority marker and helper orders), and `union/Reception desk` shows the treasury, the agreement and the member's standing. Offer and duty lists show the Union rate where it applies and "unpaid" for nonmonetary duties.
- Residents: Kenji Arai (Union President) and Mika Sato (Shop Steward) at the hall, Vincent Moretti at the Social Club, and Priya Shah and Lou Martin as Union members. Dee Brooks and Tasha Reed are independents at the court (schedule `late`, formerly `gang`). The court's dealer deals with someone in the trade or vouched for (relationship 0.3 or more).
- Old saves: an organisation the save lacks is founded on load with its fixture people seated, and residents whose records belonged to a retired group take up their present standing (`Roles.load`, `seatFixture`).
- The Union's work (2.2.5): a Shop Steward or above presses an employer to pay a member's unpaid wage claim (`Roles.represent`), which settles only what the employer can fund; the President grants worker assistance from the Union treasury, capped at what is owed and never touching the employer's debt (`assist`, `WorkerAssistance`), and calls a work stoppage at an employer in a wage dispute (`callStoppage`). Only willing members walk out (relationship 0 or more); they picket outside the door, draw no shift pay, and go back when the wages are paid or after three hours. The shop serves while anyone else is behind its counter. Committed as `LaborDisputeOpened`, `CollectiveActionStarted`, `CollectiveActionEnded` and `WageClaimRepresented`; the stoppage is saved.
- The storefront's hire offer shows the cost to the employer for a Union member ($126 a day against $120) and the income tax withheld.

### Public finance (GDD 2.1.5)
- New `dark.econ.Tax`: 6% income tax on legitimate wages and 3% sales tax on retail, in whole dollars rounded half up (`Tax.share`). Rates, the 70/30 police and civic split, the budget floors and the daily appropriation are in the fixture's new `tax` block.
- The government treasury (`gov:treasury`, $10,000 to start) receives all tax, fines and arrest fees. Each day `Tax.settle` passes the day's revenue on 70% to the police budget (`pub:police`) and 30% to civic services (`pub:clinic`), then tops each budget up to its floor from outside appropriations (`ext:appropriation`). The hourly public top-up and the `ext:payroll` source are gone. Committed as `FiscalSettlement` and `PublicFundingReceived`.
- Wages are claims (`Money.wage`, `settle`): the employer pays what it can, income tax is withheld on the cumulative amount paid so part-payments never round twice, and what it cannot pay stays owed. $180 a Union shift is $189 gross, $11 tax, $178 net. Store wages (`Stores.dayWages`, the old `owedWages` map converted on load), NPC shifts and legitimate jobs all use it; Mafia and illicit pay is untaxed.
- Retail (`Money.retail`) adds sales tax and routes by the final total, so $960 of goods is $989 from Pocket Cash and $980 is $1,009 from Checking. Used by the Gunstore, range training, clothing, the salon and tattoos, phones, furniture and service counters. Rent and private trades stay untaxed. NPC purchases pay it too, and residents only choose a meal they can afford with the tax.
- Displays: shop counters, the clothing screen and the Gunstore show the tax and which account pays; Finances lists income tax withheld, sales tax paid and the last five wage receipts (base, Union rate, gross, tax, net, still owed); the police duty screen shows the department budget, and public receipts from Lieutenant up.
- The $60 arrest bonus is removed: officers are paid wages, not commission.

### Engine cleanup
- Remaining fantasy content removed: creature sounds and their credits, the creature data's monster notes, and the first-person blade and bow rig tests. Pets and wildlife are kept.
- Medieval furniture removed with its models, lights and wreckage: armour stands, candelabras, tapestries, spinning wheels, scroll racks, thrones, butter churns, biers, hearth ovens, larders, washstands, herb beds and sundials. The target is now a "Shooting target", the sconce a "Wall light" and the weapon rack a "Gun rack".

### Security (GDD 2.5)
- Ten buildings carry CCTV, alarms or both. Cameras record offences in view to their building's tape without naming anyone; alarms tell the police where and what, not who. Panels silence alerts and switch cameras off; footage computers review and erase uncollected clips; staff collect clips into the case. Cameras can be shot out and are repaired at the store's cost. Tapes are overwritten after a day's retention.
- Security device ids moved into the fixture range (`Security.FIRST_ID`), and `bind()` re-resolves each device against the live world. Previously every save load deleted all cameras, computers and panels.

### AI
- Residents keep busy: work beats move between the workplace's stations, a spot near the post, seats and strolls, and anyone waiting at the counter brings staff back to it.
- Locked doors now open for a keyholder whose next step passes through them, not only when the trip's final destination lies across the door's line. Police staff no longer stand at their own sergeant's office door all shift.
- Near trips (under 22 m, same level) are handed to native steering whole only when nothing but a door stands in the straight line; otherwise the route is planned around walls. This removed all stuck reports in the residents' 100-second acceptance sample (previously 23 to 31).
- The police station's cell walls now run from the back wall to the bars only, opening the guard's post and the common area to the cell block door.
- Shop staff on shift buy their meal at their own counter, so the diner and the store are never left unserved at lunchtime (`CityLife.affordableMeal`).
- One victim's scene is searched once: further stains and parts only freshen the search under way, and later reports by passers-by go on the case without sending the force back (`Gore.react`, `Law.report`, 10-minute hold).
- Discovery lines reworded for the city ("somebody call the coroner", "one less gangbanger on the street").
- No shut door can be seen through; a resident behind a closed door does not see the player in front of it.
- Object proximity grids and furniture sweeps treat a clock stepped backwards as elapsed time.
- Anyone keeping watch on someone puts off a meal until the watch is over (`CityLife.score`), so a hungry officer no longer walks off mid-warning after a long day.

### Phones
- The world keeps running while the phone is open. Each make now has its own wallpapers (Kore: Dusk, Lagoon, Graphite; Aurora: Fern, Orchid, Ember), with soft light washes clipped to the glass. Kore icons are lit rounded squares with shadows over a frosted panel; Aurora icons are pastel discs with a search pill.

### Interface
- `dark.ui.ShopFrame` redesigned: a lit header band with an accent rule and kicker, Pocket Cash and Checking in chips, a carded list with group counts, a zebra-striped list with an accent stripe on the selected row and fades at scroll edges, a carded preview, a primary action in the shop's accent, a keycap close hint and a timed result toast. Stat bars gained tick marks and a value.
- Shop accents: amber for the Gunstore, rose for Clothing & Salon. The Gunstore preview shows the gun on a lit pegboard with a drop shadow.
- New `dark.ui.CounterScreen` for the diner and the General Store, replacing their plain text menu: lines grouped as hot food, snacks, drinks and everyday goods, with item icons, hunger and healing meters, shelf stock, the amount carried and Pocket Cash after the sale; Buy and Buy 3.
- The radar's police zones are a light wash, stronger towards a crisp edge, so overlapping zones no longer add up to a solid sheet. The heat zones also show on the big map.
- Interface, pickup and wanted-star sounds now use the supplied recordings (menu, map, text, weapon, money, food and illegal pickups).
- New counter goods models (`rpg.render.CityGoods`): burger, diner meal, sandwich, soda can, coffee cup, bag of chips, bandage roll, bouquet and pet-food tin, replacing the generic lumps in shop lists, the inventory, the hand and the ground.
- The inventory frame is a solid card with a soft shadow, a lit header band and keycap close hints over a deeper scrim; the shop subtitle shrinks or shortens to keep clear of the money chips; the Gunstore preview leaves room round the gun.
- The Quick Wheel is removed; the weapon wheel and the hotbar replace it.
- New `dark.ui.KeyGlyphs`: key prompts are drawn keycaps (rendered at 4x with Java2D and scaled down to the exact pixel height, cached per key and size) with vector symbols for Shift, Enter, Tab, Backspace, Space and the arrows. Used by the HUD prompts, the pickup glyph and the panels' close hints.
- Fonts bake Latin-1 as well as ASCII (`Ui2D`), so accented names such as "Maître d'" no longer show a question mark.
- `Preferences.keyLabel` names Escape, Backspace, Delete, Insert, Home, End and keypad Enter (previously shown as "Key" and a number).

### Audio
- Every gun's shot, reload, draw and cycle sound is configured, with reloads matched to each mechanism.

### Tests
- New `CityChecks004` acceptance suite (167 checks across KLASP, security, cover, police arms, melee, gore, uniforms, shop counters and residents' activity). `CITY_ONLY` now resolves sections in CityChecks, CityChecksV12 and CityChecks004, with `all004` and `fresh` as steps.
- Faction checks rewritten for the three organisations: the Union ladder from the steward to the presidency with the 5% wage checked against the store's actual payment, the catalogue and ladders, executive and police conflicts, suspension and split shifts, and an old save without the Union loading into the new structure. Union representation, assistance and a stoppage only the willing join are checked at the diner (`unionWork`). New `e01taxes` section: rates and rounding, a part-paid wage withheld on the cumulative amount, replayed events, the $999/$1,000 routing boundary with tax, refused purchases, the daily settlement and floors, untaxed rent, receipts, and save and load. The full suite is 612 checks.
- `officerAhead` now stands the player where the officer has a clear line of sight, instead of wherever the officer last faced (which could be the police station wall).
- `officerAhead` also starts the officer fed and rested, so a lunch break cannot pull them away mid-warning.
- Test fixes: officers' leftover leads and attackers are cleared between sections; melee sparring now happens on open ground with the crosshair-independent soft lock, the target held at its own height and bystanders moved clear.

## Alpha 0.0.0.3 - Take Cover, Take Calls

Developer: Hoodie

### Phone (GDD 13.6)
- New `dark.phone.Phone` service: owned devices (Pane Phone, Kore ePhone, Aurora Phone) with stable ids, one active device, per-device preferences (accent, wallpaper, ringtone, appearance, tile size) and per-device photo albums (ten slots, JPEG bytes kept inside the save, never loose files; 960x540 or 540x960, re-encoded under 512 KiB). Contacts, message threads and call history belong to the resident. A one-time starter Pane Phone grant at creation, and a logged migration grant for saves made before phones.
- New `dark.ui.PhoneScreen` (an `rpg.ui.Screen`): the active device drawn at the lower right with its own shell (Pane: angular coloured body, hardware Back/Home/Search; Kore: rounded body with island and home bar; Aurora: slim body, punch-hole, on-screen keys), its own home screen (Pane live tiles with real counters; Kore 3x2 icon grid with badges over a wallpaper; Aurora clock/balance widget, icon grid and an app drawer) and its own view transitions (panorama slide, push, rising sheet). Opens in 300 ms, closes in 250 ms.
- Exactly six apps by stable id: contacts (known residents, calling, recent calls), messages (threads, unread counts, mark-read on open), map (open the full map, set or clear a waypoint shown on the minimap and map), town (Opportunities, Missions, Finances, Character, Legal, Market and Duty tabs reusing the existing service pages, drawn inside the phone through `Services.sink`/`Services.capture`), camera (viewfinder with zoom, capture, gallery with full view and confirmed delete) and settings (one brand-specific setting set per device, device switching).
- World-active modes (GDD 13.6.5): `Screen.worldActive()`; the live camera and a connected call release the pause (`Hud.paused`/`worldActiveScreen`), keep mouse look, and never fire weapons; hurt, a fight, a pursuit or custody force the phone away and end the call.
- The phone in the hand (GDD 13.6.4): `Actor.phoneUp`/`phoneShell` raise the right hand before the chest (`Rig`) holding a slab in the device's body colour with a lit screen (`Gfx.phoneProp`); the opening animation drives the raise.
- Camera: selfie mode (Left/Right) swings the view to face the resident; photo deletion asks for confirmation; Aurora gains home arrangement and navigation style (gesture handle or three keys), saved per device.
- Calls: outgoing (dialing, connected or no answer) and incoming (ringing with a HUD notice, answer/decline, missed after 20 s). Messages and calls are only produced by world events: an opportunity discovered, an entry task passed (the giver also rings), a promotion earned, overdue rent. Deliveries are deduplicated by key.
- Camera capture: `rpg.Main.capture` renders the next frame with no interface and hands the image to the device; the viewfinder hides every HUD fragment (`Screen.hidesWorldHud`) and narrows the field of view for zoom (`Hud.cameraZoom`, read by `Gfx`).
- Input: Phone moved to Up Arrow (settings version 3 migrates older bindings); new NAV_LEFT/NAV_RIGHT menu actions; `Screen.nav(dx, dy, confirm, back)` routes the arrows, Enter and Backspace to an open screen. Back pops one view, then closes. The phone refuses to open in custody, during a pursuit or a fight, and holsters a drawn gun.
- Electronics counter: "Can I see the phones?" at the General Store's staff, buying through the normal purchase routing to `biz:store`; the previous phone is always kept.
- Information rows too long for one line break onto the row's second line instead of being cut off.
- `Ui2D.texture(BufferedImage)`/`release(int)` for run-time textures (gallery thumbnails, released when the phone closes).

### Combat
- `rpg.combat.CombatSystem.DamageModel` hook; DevCity installs `dark.combat.Ballistics`, which replaces the inherited RPG arithmetic (protection, rolls, wards, damage numbers) for city combat. A hit takes a share of the victim's maximum health by calibre, range and hit location: firearm head shots are lethal (shotgun pellets within 15 m), arms 0.55 and legs 0.65 of the trunk's share, body armour covers the trunk only and wears down. Melee shares come from the weapon; explosives hand over their blast share.
- Shotguns: pellet potential is no longer floored to zero (the cause of shotguns doing no damage); within 6 m a killing charge tears off the part it hit (`Projectile.tear`, `Gore.tear`), as blasts do.
- Firearm rounds carry their weapon; the random damage roll is gone.
- Localized injuries now matter (GDD 16.5): `Actor.hurtLegs/hurtArms/hurtTorso/hurtHead` read the wound model; a hurt leg cuts run speed by up to 45% (walk 20%), a hurt arm widens spread by up to 150% and lengthens reloads by up to 60%, a hurt torso halves stamina recovery at worst. Full treatment clears them.
- Cover rewritten (`dark.combat.Cover`): a tap of Left Alt (fires on release, so Alt chords never trigger it) searches all round the player within 4.5 m, preferring the view direction, and runs the player to the best surface before settling in. Shots from cover leave from above low cover or past the edge of tall cover toward the camera's aim point (`Cover.muzzle`), fixing rounds striking the cover itself. The player's rounds now start where the camera line passes the shooter, not at the camera. The surface check is probed from the cover line. Cover's movement rewrite no longer leaks into later frames (`PlayerController.update` restores the intent).
- `Loadout.update`: a firearm that reaches the player's grids is slotted into the four-slot holster, replacing the drawn (or last) gun of its class when full; the replaced gun is dropped in front of the player.

### Law and custody
- `dark.law.CellBlock`: cell doors of the holding facility open at 06:00 and lock at 23:00; at lights-out the guard calls inmates in with a 25 s grace before walking them back. The jail hatch and the prison laundry cart are reachable again.
- A guard right beside the hatch now catches the attempt at once; further off, the time a guard spends watching adds up over the attempt, so a guard glancing over and walking on can still catch it (`CityLaw.hatchSeen`).
- Booking issues the inmate uniform; release recalls it. Prison bunk offers sleeping until the cells open.
- Booking, escape and arrest notices shortened; the full booking line stays in the record.

### World and NPCs
- `Door.access` and `Door.admits`: staff-only doors (police booking, sergeant, cell block, chief's office, prison secure and loading doors, hospital secure room, store stockroom and service doors, Yakuza back office, Family office) open for authorised actors and are routed through by authorised NPCs, which removed hundreds of stuck-at-door reports in the acceptance run.
- Fake façade doors replaced by sealed walls (`DevCity.sealedEntrance`), fixing invisible walls at 264,195 and 289-291,186.
- Police uniform (duty shirt with badge, name plate, radio and duty belt; peaked cap; boots) and inmate uniform (jumpsuit, trousers, slippers) painted in `Skin`; officers and medics wear every issued garment. `Corpse` gains "Take clothes"; garments picked up become carried items until put away in a wardrobe (`Wardrobe.putAway`).

### Interface
- HUD: weapon icons, fist included, share one fixed box (`Ui2D.imgFit`); loaded/reserve ammo in the heavy face; Checking appears in blue beneath Pocket Cash whenever it changes, during purchases or on Show HUD, each with its signed change; wanted stars enlarged with dark backing and no text beneath; the police alert box was removed; needs are small chips; the notification queue wraps to two lines instead of cutting text off; the custody panel is one title line and one routine hint.
- Minimap and map: police zones tint their whole area with a breathing fill, a deeper edge band, the type's edge pattern and a turning sweep; the full map now draws zones and lists them in the legend; far-off shop blips are no longer piled on the minimap rim.
- Inventory: sorting and category tabs removed; a cleaner tray with category-tinted item plates and heavier labels.
- Loading screen tips: large Medium type on a dark band with a gold TIP tag.
- Clothes counter: nothing is tried on until picked; the camera framing avoids walls, furniture and people.

### Dialogue
- Resident conversations: "Just chat" and "Tell me about yourself" merged into one conversation; dead-end suspension and ineligible-offer lines removed; the landlord's per-apartment list collapsed into one "rent a room" option; the phone's old Contacts and Getting started dialogs removed.

### Audio
- Every gunshot rebuilt from "The Free Firearm Sound Library" (CC0) 96 kHz recordings: near and mid-distance takes of the same gun layered on their onsets, low end restored, gently compressed, faded and resampled to 44.1 kHz mono. Sources listed in `sounds/CREDITS.txt`.

### Stability and diagnostics
- `rpg.Breadcrumbs`: a 200-line trail of screens, tabs and buttons flushed to `saves/session.log`; a session that ends without a clean exit is reported as `saves/crash-native-*.txt` on the next start. Crash logs append the trail. The JVM writes `saves/hs_err_pid*.log` on a native fault. The frame guard also catches `StackOverflowError` and `LinkageError`. Shop previews are guarded.
- F10 state inspector no longer dereferences the inherited shop economy in city mode (crash fix).
- Saves: each city section loads independently and a section from an older version resets with a notice instead of failing the load; legacy role names map to current roles (`Role.parse`).

### Tooling
- `CITY_ONLY=section,section ./gradlew cityAcceptance` runs single acceptance sections.
- The acceptance run passes 398 of 398 checks.
- New acceptance checks: cover (auto-run, blind and aimed fire over low cover, leaving), phone (starter grant, Up Arrow, messages from events, keyboard navigation, town tabs, waypoint, ten-photo limit, incoming call, three devices with a setting each, save/load), Left Alt and Up Arrow bindings with migration.

### Version
- Game version Alpha 0.0.0.3.

## Alpha 0.0.0.2 - Street Smarts

Developer: Hoodie

### Front end and interface
- Title screen replaced by a black text menu (Continue, New Game, Load Game, Settings, Quit) with a Load Game page and profile deletion with confirmation. The inherited studio/torch title scene, login area and Updates panel were removed (`rpg.ui.TitleScreen`, `rpg.world.TitleStage` rebuilt as a plain studio).
- New character creator (`dark.ui.CharacterCreator`), replacing `rpg.ui.Creator` and `dark.ui.IdentityForm`: tabs Identity, Body, Face and Hair (legal first and last name plus nickname; sex, build, skin tone; eye colour, facial hair and its colour; hairstyle and hair colour). Every look choice is free at creation; tattoos are only sold in town. The preview never turns on its own (drag or the turn buttons), zooms with the wheel and frames the face on the Face and Hair tabs.
- The software cursor is now drawn on every pre-game screen; it had been hidden while typing a name (GLFW hides the system cursor and the identity loop never drew one).
- Modern restyle across all panels (`rpg.ui.Style` palette, flat cards, white-filled hover buttons, accent-underlined tabs, menu rows). Gold fantasy hex colours remapped in `rpg/ui`, `dark/ui` and `Main`.
- Fonts: HelveticaNeue family from the Asset Queue assigned per the brief (Black: money and wanted level; Black Italic: DEAD/ARRESTED; Heavy: mission titles; Heavy Italic: action prompts; Bold/Bold Italic: menu items and hover; Medium: sub-menus and settings; Regular: location names; Italic: notes; Light: dialogue; Light Italic: notifications and texts; Thin Italic: weapon-wheel ammo; Ultra Light: loading tips and legal; Ultra Light Italic: credits). The old ComicBook, FrizQuadrata, Morpheus, Arial Narrow and Skurri fonts were deleted.
- HUD per GDD 13.1: a Status block top right (clock and weekday, heart and health bar with a critical pulse, armour, stamina/Focus while active, green Pocket Cash, blue Checking, weapon icon or fist with loaded/reserve ammo and reload prompts; fades after five quiet seconds, H holds it on screen). Stars and the police alert sit below it, the location name bottom left.
- Radar (`dark.ui.CityRadar`): a baked top-down map of the world, a camera-rotating minimap bottom left with rim-clamped blips and Asset Queue `radar_*` icons (including the supplied `radar_police.png` for both stations), a full map (M) with hover labels, district names and a legend, and police perimeter overlays.
- Full-screen screens (`rpg.ui.Screen`): the world pauses and every HUD fragment hides while one is open.
- Removed: all music (`rpg.audio.Music`, 171 MB of tracks, level-up jingles, music moods and the volume setting), the chat box (warnings now go to the notification queue), first-person view and its animations (V now switches shoulder), the Inventory/Character/Skills/Journal/Magic/Faith tabs (TAB is the inventory with a Resident panel: status, standing, worn), bloated HUD fragments (honour toast, bounty notice, region banner, XP drops, level banner, milestone, wanted), squad and companion UI, and the related console commands and key bindings.

### Skills removed
- Players no longer gain experience or levels. `rpg.skill.Progression` and `MovementPractice` were deleted along with every XP award call (combat, parkour, swimming, theft, crafting, gathering, magic and more), the level-up banner, XP drops, the level-up "Holy Light" beam and glow, the level-up cheer pose, the mastery capes and hoods sold at the debug terminal, the experience lamp (and its quest reward), the skill guide, the XP rate settings, the Lua `skill`/`skills` hooks and the XP accounting invariant.
- Skill gates removed from everything the player can reach: equipment requirements, throwing and firearm-family requirements, pickpocketing (a fixed 55% chance) and the lockpick requirement level.
- Parkour stays and is fully open: every Agility read goes through `Actor.agility()`, a fixed fitness profile. The player's is `Player.FITNESS` (50), which clears every move (vault, climb, hang, shoulder charge, hauling out of water); residents keep their role fitness (GDD 6.1 officer archetypes). The player's maximum stamina is now 125 (was 100).
- `rpg.skill.Skills` is now documented as a fixed ability profile set from fixture data; levels are still stored on the old scale so earlier saves load.

### Map
- DevMap split into DevCity (urban grid, west) and DevTown (suburban, east): `DevCity.inTown`, jurisdictions WILDS/TOWN/CITY, taller storeys towards the city centre and houses with lawns in DevTown.
- DevTown Police Department (front desk, duty room, chief's office) with its own officers, patrol and districts; four districts (Westside, Downtown, North DevTown, South DevTown) with their own Heat; warrants are issued by the department owning the district.
- New places: Gunstore range, warehouse yard with breakable cover, the Yakuza import office, and the State Prison (intake, property room, four cells, common area, mess, workshop, laundry, loading door, release desk).

### Weapons
- 27 firearms (nine GDD classes, three tiers each) with the GDD's canonical names and prices; stats rise Tier I to III. Procedural voxel models (`rpg.render.GunModels`) build every model with its attachments.
- Attachments (optic, suppressor, laser), one paid stat upgrade, colour finishes and camo, stored per gun (`ItemStack.mods`, saved).
- Gunstore screen (`dark.ui.GunstoreScreen`, shared `ShopFrame`): Buy guns, Ammo and gear, Modify, Finish and Range tabs with free previews and stat bars; services in `dark.combat.Gunsmith`.
- Melee weapons (knife, baseball bat, pool cue, axe, baton) and explosives (grenade, sticky bomb) with bouncing, sticking, blast damage, glass and wood breakage (`dark.combat.Explosives`).
- Range training (`dark.combat.RangeTraining`): ten hits in sixty seconds for $100; the first pass unlocks Focus.
- Recorded gun, reload and explosion sounds (CC0; see `sounds/CREDITS.txt`), muzzle flashes, impact effects and breakable cover.
- Aiming zooms by optic; recoil kicks the camera; the laser shows a dot.
- Prices of $1,437.50 and $1,887.50 in the GDD are stored as $1,438 and $1,888 because the ledger keeps whole dollars.

### Combat
- Cover system (`dark.combat.Cover`): C takes cover against low or tall surfaces, moving along them, peeking, blind fire and leaning at corners. Armed residents under fire take cover (`CombatTactics`).
- Focus (`dark.combat.Focus`): slow time on Z, drained in real time, regenerates after ten calm seconds.

### Clothing
- Clothes screen (`dark.ui.ClothesScreen`) used both in the shop and at home: buy, try on for free, wear, take off and manage up to ten outfits, with a framed camera on the character. The old dialogue menus were removed.

### Factions and employment (GDD 3)
- The role system was replaced by memberships: four factions (Law Enforcement, Criminals, Mafia, Yakuza) with five tiers each, and employment records (service work, merchant, medical responder, illicit contracts).
- Compatibility rules (for example, police cannot hold criminal memberships), per-faction approval from -100 to 100, duty and approval gates, a milestone mission for every promotion, recorded succession at the top tier, and order caps per tier. Player-founded groups were removed until a later expansion.
- Yakuza added (Kenji Arai and Mika Sato, the import office, entry and duty tasks); the street gang is now the Criminals ladder (Lookout to Leader); 16 milestone missions.

### Wanted system (GDD 6.1, 6.3 to 6.7)
- Zero to six stars. Each incident carries a tier, a peak that never decreases and a contact flag; tiers 5 and 6 escalate from a new serious incident at four stars or more.
- Identification through appearance, clothing, a visible weapon, a known associate and camera footage. Officers each have an awareness stage with separate recognise and forget thresholds.
- Investigation tasks staffed by the most serious, most recent cases first. Scene, investigation, containment, search and residual perimeters appear on the radar. Officers working a case can review it from the Duty menu.
- Star phases: outlined, developed, filled, flashing on lost contact, and a red Heat marker for residual attention. Flashing respects reduced motion.
- A roster dispatcher sends patrol, tactical and reserve units by tier, and essential services never close. Contradicted warrants are stayed rather than cleared.
- Armed assault (a firearm hit) is a new tier-4 offence; murder is now tier 4.
- Booking routes tier 4 to 6 to the State Prison with 10, 15 or 20 minute sentences (cap 20, outstanding time carried). Prison sleep gives no credit; the County Jail's bunk offers sleep until release at 48 game minutes per active minute.
- Prison workshop (`dark.ui.PrisonLaborScreen`): sort 15 pieces at 80% accuracy in 60 seconds for 120 seconds off, with a relaxed pace option. The laundry-cart escape needs a workshop session.
- Dying in a pursuit or as a fugitive is a recapture into custody. Police now carry batons.
- The custody banner names the facility and its options; prison cell doors carry their own name.

### Controls
- Crouch defaults to Left Control. Settings files now carry a version (`Preferences.VERSION` 2): settings saved by older builds have Crouch moved to Left Control, and any action that held Left Control returns to its own default.

### Model quality pass
- New acceptance section (`dark.CityModelChecks`) that builds every gun bare and fully fitted and checks:
  - every gun has a body;
  - fitted parts show;
  - suppressors add length and optics sit visibly;
  - the three models in a class have distinct silhouettes;
  - handguns are shorter than rifles, shotguns and machine guns.
- The same section renders contact sheets (`city-50a-guns-bare`, `city-50b-guns-fitted`) and side-on held and aimed shots of a Tier II gun of every class (`city-51-held-*`).
- Gun model fixes from the review (`rpg.render.GunModels`):
  - Scopes are now a solid tube on two steel rings, with glass at both ends (they had read as a floating rail).
  - Magazines are fuller, with a lighter front edge and a steel baseplate, and curved magazines sweep forward more.
  - The KSG-12 now shows its twin magazine tubes; the Raijin 12 now takes a box magazine, so the three shotguns no longer look alike.
  - Bipods have a clamp and thicker folded legs.

### Economy
- New characters now start with $100 Pocket Cash and $0 Checking (GDD 2.1 and 4.2; was $500 and $1,500).

### Cleanup
- Version set to Alpha 0.0.0.2.
- Deleted: `rpg.Acceptance`, `rpg.Gallery`, `rpg.ui.Creator`, `dark.ui.IdentityForm`, `rpg.ui.Squad`, `rpg.ui.SkillGuide`, `rpg.skill.Progression`, `rpg.skill.MovementPractice`, and the acceptance, ShadowVeil and gallery Gradle tasks.
- Unit tests for removed features were deleted or trimmed (first person, music moods, honour toast, skillcapes, XP gain and the XP-on-death level), and `PreferencesTest` was updated to the current key actions. `PolishSystemsTest` and `MeleeAimTest` were lost during this cleanup and are not restored. They covered inherited jail-bounty, foliage, cell-wall and melee-aim behaviour.

### Known issues
- The phone has not been reworked yet; it waits on the final phone design.
- Fantasy systems that DevCity switches off (fishing, farming, mining, crafting, magic, prayers, dungeons, guilds, monsters, mounts) are still in the code with their internal skill numbers. They cannot be reached in DevCity.
- The prison interior is dim from inside a cell.
- Only playtested by Hoodie.

## Alpha 0.0.0.1 - Genesis

### Project and engine
- Brought the Astratto engine into `DarkProject/Astratto` as an independently buildable module, bumped to 2.1.0.
- Brought the inherited game layer into `DarkProject/game` (project `darkproject`), built against `../Astratto`. Inherited fantasy systems (monsters, encounters, animals, dungeons, shrines, the fantasy economy) stay in the code but are switched off on DevCity.
- Astratto 2.1: an importance-based light budget with frustum culling, and shared-memory batched tile culling (see `Astratto/CHANGELOG.md`).

### DevCity (new map, `dark.world.DevCity`)
- A 500x500 map: a 384x384 street grid (8x8 blocks, double yellow centre lines, crosswalks, sidewalks, street lamps) forms the DevCity jurisdiction, ringed by wilderness with forest and ponds.
- Landmarks around a central plaza: General Store (ATM, stockroom, loading bay), vacant storefront, DevCity Apartments (4 rentable units), Police Department with jail (3 cells, common area, escape hatch), Hospital (ward, secure room), Gunstore, Corner Diner, Clothing & Salon, Restaurant (mafia front), Supply Warehouse, Garage and basketball court (gang), three parks. The remaining blocks are filled procedurally: taller towards the centre, houses with lawns at the edge, plus 22 resident homes.
- Modern block textures (asphalt, road lines, crosswalk, sidewalk, concrete, floor tile) in the unused ore-rock ids, with matte PBR. A warm "island" climate.

### DarkProject systems (`dark` package)
- Ledger: one atomic money ledger with declared external sources and sinks, idempotent event ids and reconciliation.
- Money: Pocket Cash (max $10,000), Checking (tiered cap $25k to $2m), Savings (milestone unlock); $1,000 purchase routing; payout overflow claims; ATM; death and arrest fees.
- Stores: finite stock, store accounts, supplier imports with delivery events, NPC purchases, shoplifting and register theft, a player-run storefront (order stock, set prices, hire, pay wages, take profit).
- 20 fixture residents with roles, homes, schedules, traits and ambitions (CityLife routines layered on the inherited brain); daily wages; NPC petty theft.
- Roles: 8 exclusive roles with rank ladders and permissions, organisations, the opportunity lifecycle, entry tasks, paid duties, promotion and succession, crew helpers and orders, territory and business affiliation, founding a group.
- Tasks: one task framework (go/use/serve/deliver/carry/treat/collect) used by every path.
- Property: leases, rent cycle with grace and eviction to reclaim storage, keys, lockers, furnishing, roommates, one safehouse with a wake preference.
- Needs (hunger, rest, fatigue), wardrobe (owned garments, 10 outfits, finite clothing stock, salon, tattoos), accessory and tattoo skin overlays.
- Law: witness-based cases, a fictional fine/custody table, fines through the ledger, formal arrest losses, evidence custody, active-time sentences, jail meals and bunk, a hatch escape with a failure state, fugitive status, recapture, release, police powers with grounds, misconduct.
- Social Profile (4 tiers) and directional relationships (friendship, romance, roommates).
- Loadout: 2 handguns + 2 long guns, serial ownership, gunstore and personal lockers, role-issued pistol. Hitscan firearms with new pistol and rifle models.
- Loadout selector (GDD 13.2): holding TAB in DevCity opens a four-slot wheel in place of the inherited quick wheel (`RadialWheel.Selector` hook, `CityHud.Selector`). It shows each slot's name, loaded/reserve rounds, ownership and unavailable reason, plus a bounded read-only list of other carried items. Release over a slot draws; release in the centre cancels; no switching while restrained or down. Number keys 1-4 still draw directly and 5 holsters.
- Slung long guns: long guns carried in the holster are drawn on the back, crossed diagonally, butt at the hip and muzzle over the shoulder (`Gfx.slungItems` hook, `Loadout.slung`, rifle case in `Rig.sheathPlace`). A drawn rifle that is put away uses the same placement.
- Recovery: player death and arrest losses applied per GDD section 7.3 (custody-aware); NPCs downed, then treated by a medic or recovered at the hospital.
- DevCity HUD: cash and Checking on money events, police alert, weapon and ammo, tracked task, notification queue, critical needs, custody timer, building signs, minimap moved lower-left, text-size setting. A phone menu (P/J). Fantasy panels hidden.
- Save/load of the whole city state.

### GDD compliance pass (A24, A31-A46, GDD 2.1, 2.1.1, 6.1, 14)
- Identity-only character creation (`dark.ui.IdentityForm`, `Main.identity`): first name, last name and nickname, all required (trimmed), Create and Cancel; no appearance screens. The profile stores the legal name (`Profiles.Profile.first/last`), and the nickname is the everyday name. `City.legalName()` and `formalName()` are used in booking records; greetings use the nickname. Title-screen cards show the legal name instead of the inherited RPG levels.
- Equipment-driven appearance: new residents start with no garments and render in non-removable base underwear. `Appearance.bare` (top/legs/feet bits) is set by one resolver, `Wardrobe.project`, shared by the player and residents. `Skin.underwear` paints bare skin and briefs and clears loose outer layers; `Gfx` drops skirt, hem and shoe geometry over empty slots; the figure cache key includes `bare`. `Appearance.copy()` now carries `bare`; without it, figures were rebuilt fully clothed. Free starter garments were removed (`starterGarments` is no longer read). Main slots can be emptied, and an outfit with an empty slot unequips that slot. Residents wear real garment instances (`Wardrobe.dress`, `Residents.dressAll`; the fixture's `wear` list or catalog defaults); `modernise()` (direct look assignment) was removed. Police and medics wear issued uniform garments (`issuedGarments`). The player's uniform is issued and returned with the role (`Wardrobe.issue/recall`), and clothes worn before go back on.
- Unified enforcement framework (`dark.law.Enforcement`), hooked into `Law.crime` and `CityLaw.reported/payFine/booked/release/escape` and into recovery after death:
  - incidents with private ground truth; reports with source, attribute, confidence and reliability, deduplicated by source so retold copies never corroborate;
  - identification stages from person of interest to warrant; contradicting evidence clears a suspect without deleting the incident;
  - citations and warrants as separate obligations (fine and custody), with Checking-only partial legal payment and duplicate-request rejection;
  - 0-3 stars with outlined (searching) and filled (pursued) states, contact needing recognition by confirmed identity or matching clothing, a search budget leading to dormancy, and reactivation on a warrant encounter; levels 4-6 are configured but unavailable;
  - two districts (Westside/Eastside) with bounded Heat decaying on the world clock;
  - institutional and public notoriety counted once per communicated event;
  - news notices with a temporary Gunstore restriction (essential services stay open);
  - store stock counts that file anonymous reports;
  - a two-officer dispatcher that sends searches to the last sighting.
  - HUD: `CityHud.Stars`, six positions. Phone: Legal panel (warrants, fines with payment, history, search areas, Heat, notoriety; department cases for officers). Tuning in fixture block `enforcement`; new offence `DEALING`.
- Illicit commodity market (`dark.econ.Market`), GDD 14:
  - three fictional commodities (Package A/B/C) and three dealers who are existing residents (Kip, independent; Tasha, street crew; Sal, the Family) across both districts;
  - real stock in hidden containers and funded ledger accounts, restocked by declared imports;
  - seeded daily quotes with a spread and 30-minute snapshots (stale quotes refused);
  - atomic buy/sell checking contact, presence, schedule, quantity, stock, capacity (12, or 20 with the lining upgrade), routing, funds, the Pocket Cash cap (with the permitted quantity shown) and request id;
  - weighted-average cost basis; 40-unit safehouse locker storage;
  - daily seeded demand and supply events (the supply event is a declared transfer between dealers);
  - trade risk through `Law.crime` (the dealer never reports);
  - packages lost once on death and seized into evidence on arrest; statistics and once-only milestones.
  - Trading uses one vendor flow (quote, quantity, preview, confirm); the phone has a Market tab. Fixture block `market`.
- `CityChecksV12`: A31-A46 (61 checks). A24, A25, A26 and A20 were updated to the identity-only creator, the underwear start, empty-slot outfits, and identity and appearance across a reload.

### Cleanup (inherited leftovers)
- Weekdays renamed from Solday...Sterday to Sunday...Saturday everywhere (`WorldState.WEEKDAYS`, schedules, dialogue, quest data, tests; `Schedule.SOLDAY` -> `SUNDAY`).
- The application window icon was removed (`Main.programIcon`, `halved`, `ui/program_icon.png`).
- All references to the source project's name were removed from code, data and docs, along with the census tools that read files outside DarkProject (`game/tools/census`). `AstrattoNative` now looks for the engine under `Astratto/`.
- DevCity wording: witnesses call the police, not "the watch"; noble greetings are switched off; "Guards!" became "Police!".
- Settings controls are relabelled for DevCity (Holster, Weapon selector, Phone, Handgun/Long gun slots); unused spell, companion, XP and spare-slot bindings are hidden (`Preferences.Action.unused/listed`). The default profile name is now "Resident".
- Lockers opened as a window (gun and storage lockers) no longer show the inherited bank's seal, title, gold count or "Deposit Gold" button in DevCity; they show the locker's own name (`Windows.VaultWin`).
- The title screen's Updates panel now reads `gamepatches.md`, which is bundled into the jar; it had looked for a non-existent `patchnotes.md`.

### Fixes
- Firearm slots no longer reshuffle when a gun is drawn. `Loadout.slots()` had ordered guns by holster position followed by the hand, so drawing slot 1 moved the other handgun into slot 1 and a second press of 1 drew it instead of holstering. Slots are now ordered by serial within each class.
- `Loadout.holster()` caches the container instead of scanning every world object on each call (it is now also queried per frame by the renderer).

### Build
- `./gradlew installDist` (or `distZip`) produces the playtest build: `bin/`, `lib/` (engine jar with the native DLL and shaders), `addons/` and a `Play DarkProject.bat` launcher that runs from its own folder. Requires Java 21 or newer. Stale ShadowVeil header comment in `game/build.gradle` replaced.
- `docs/testing.md`: which suites to run before a playtest build and how long each takes.

### Audio
- Firearms now use real recorded gunshots: "Gunshots" by kurt (OpenGameArt, CC0). The .22 Pistol and .22 Magnum recordings are the handgun bank and Black Powder is the rifle; each was trimmed to the shot, mixed to mono and resampled to 44.1 kHz (`sounds/firearms/`, credited in `sounds/CREDITS.txt`).

### Documentation
- `docs/reuse-manifest.md`: the GDD 9.4 reuse manifest (source revision, destination, disposition, reason, tests).

### Known issues
- Frame time on the bench went from 12.56 to about 14.8 ms mean during this pass. The extra time is in GPU and swap wait rather than game logic, and needs profiling.
- Commodity labels are placeholders (Package A/B/C, with no icons yet). The trading panel is dialogue-based rather than a dedicated window.
- Map overlays for search areas and Heat are text (phone Legal page) rather than drawn on the minimap.
- Only playtested by Hoodie.

## Alpha 0.0.0.7 - Profile and audit changes

Developer: Shadow

- Added a section-level GDD 0.2.0 audit index in docs/gdd-implementation-audit.md with explicit unverified status and concrete population, banking and camera discrepancies
- Removed unused RPG combat/total-level metadata from profile serialization and updates; old extra JSON fields remain ignored

- Sequential rebuild also failed in Astratto:compileJava with AccessDeniedException on cached jlayer-1.0.1.jar; verification remains blocked

### Ledger integrity and acceptance fixture follow-up - Shadow
- Added preflight overflow rejection for destination balances and external inflow/outflow totals, preserving source funds, transaction logs and event retry eligibility on refusal
- Added two regression scenarios covering boundary transfers, retry after making capacity, and save/load of saturated external counters; both passed with the standalone Java runner
- Fixed the save/load acceptance fixture to handle an unaffiliated resident without dereferencing a missing membership
- Java compiler API reported successful compilation of all 261 game source files against packaged dependencies; file-manager cleanup still reports a dependency archive path access error. This is not a successful Gradle build or engine rebuild

- Targeted real-engine save/load and invariant checks passed 24/24 on the updated source; standalone ledger overflow scenarios passed 2/2

- Reduced asphalt aggregate contrast/density and road-line paint fragmentation in the shared material generator; fresh before/after screenshots reviewed, remaining visual deficiencies explicitly retained in docs/visual-release-gate.md
- Visual tour completed 11/11 checks on the material revision; no asset family is certified at the visual release threshold

- Guarded-recovery fixture now waits for the medical phase before serving its test sentence; the custody/market/invariants chain passed 82/82
- Corrected firearm animation fixture replacement to account for removed guns in the item-conservation ledger
- Cover movement now preserves proportional wall/peek corrections and uses direct velocity steering; added an idle-settling regression

### Devmap review follow-up

- Cover uses proportional steering to settle against its surface and clears its approach and lean on relocation or interrupted movement. The cover and uniform checks passed 24 of 24.
- The retail counter now uses a laminate top and inset panels. Its register keeps the separate display, casing and key materials when mounted.
- Charcoal pinstripes use a separate cloth swatch and matched stripe tones. The jacket now covers the light shirt pixels along its articulated elbows.
- Weapon warnings carry the officer’s validated observation into the existing evidence path. The wanted sound check now supplies a witnessed report. The combined interior, cover, uniform, police and audio run passed 65 of 65.
- The installed Windows launcher completed 11 of 11 tour checks with the earlier packaged build.

- Prevented CCTV from recording the player under the developer invisibility setting. The register scenario confirms no clip or identifying report for the invisible player.
- Fixed false navigation arrival caused by using the resident-to-destination distance as local reach. Cordon duty now records arrival only near the assigned post. Dispatched officers can cross routine patrol boundaries to reach their current assignment. Retained units keep their place on the response roster.
- Rotated city navigation priority across residents to distribute the per-frame route budget and shortened deferral of the whole city schedule after an individual route fails. The targeted resident sample reached a longest stationary interval of 57 seconds and passed with item conservation.
- Registered crate salvage in the item ledger and the holster fixture weapon in its setup. The targeted conservation check passed.
- Added a storefront lintel, coping and purpose-built retail shelving alongside the revised checkout. The native tour and interior run passed 14 of 14. The latest staged Windows launcher passed 27 of 27 tour, interior and cover checks.

- Corrected residential bed direction and sleeper placement on the assigned floor. Added an orientation and access sweep of 31 beds, and captured both floor levels to refine mattress alignment.
- Kept valid weapon warnings active through unrelated searches while the officer still sees the weapon. Updated the population acceptance fixture to check the settled mix outside player visibility. Both require a final aggregate on current source.

Final targeted results: bed alignment and police warnings passed 36/36 (game/build/sleep-align-review.log). The updated population fixture passed 19/19 (game/build/population-review.log). A full aggregate including these changes is still outstanding.
