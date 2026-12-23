# Staff Log - Astratto North

Kept by Hoodie, Lead Developer. Only what's worth remembering: great work, bad work, warnings, hires and firings. Newest first.

## Roster

| Name | Job | Since | Standing | Warnings |
|---|---|---|---|---|
| Todd Williams | Raids and police | 2026-12-23 | Good. 15:00 raid at 7.5, dark raid at 7.5, 18:00 raid at 8.5 | 0 |
| Howard Jenkins | Daily life and economy | 2026-12-23 | Good. A full month holds together in the game | 0 |
| Jon Smith | Ragdolls, blood and gore | 2026-12-23 | Good. Best reports. Hurt pose at 5.5 and 6, not in the game yet | 0 |

Nobody has been fired or replaced so far.

## Log

- **GOOD - Adam White:** Found that the game loads an engine older than the source, before measuring anything against it.
- **GOOD - Jim Greene:** Reported the broken build with the exact cause, and warned that queued runs were on old classes.
- **GOOD - Jim Greene:** All 82 smart objects listed on the first day, with a question mark on everything he hadn't traced.
- **BAD - Jim Greene:** Top finding was that residents stand beside their beds all night. They sleep in them; he'd read half the code. Caught before anything was changed.
- **TEAM:** The North roster is now Jim Greene, Adam White and Alex Brown, set by the statute and `division/North/northteam.txt`. Jon Smith, Howard Jenkins and Todd Williams were not fired; their open work was handed over. Daily logs are in `division/North`.
- **GOOD - Todd Williams:** cs41, the best 15:00 raid so far. A woman with a lowered gun is warned and gives up, where the raid before had shot her. He scored it 7.5, half a point under the lead.
- **BAD, then GOOD - Howard Jenkins:** A run lost because his test folder was missing new police code. The same hour he changed the tool so every test folder holds a whole frozen game.
- **GOOD - Howard Jenkins:** The town package is in the game and passes the old saves and a full month there. First month in the real game that holds together.
- **GOOD - Todd Williams:** Took back a pass of his own that Hoodie had already accepted: the prisoner who counted as walked out had come back in.
- **GOOD - Howard Jenkins:** Struck his own passed test because it ran on a mixed build, then found that old saves could lose locals, fixed it the same hour and looked up all 114 people who leave by hand. The mistake was his to begin with.
- **GOOD - Jon Smith:** The hurt pose holds on film for the first time (5 from both sides by his own, stricter score), and his own broken scene led him to a real bug with leg shots.
- **GOOD - Todd Williams:** 15:00 went from 5.5 to 7 and the dark raid to 8. The crew now talks about what really happened to them. He also spotted that Howard's meal breaks would have given the police away before the knock.
- **GOOD - Howard Jenkins:** A 30-day town that feeds itself (8 of 8), with a side by side table that showed exactly what 50 paying locals do and why the restaurant is too big.
- **GOOD - Jon Smith:** After three misses he tested the pose without the fall and found the real fault: the trunk never touched the road. He also reported that his own compile had disturbed Howard's speed test before anybody noticed.
- **GOOD - Todd Williams:** cs24: 32 of 32 and an 8.5, from a 5.5 the same morning. He found that everybody reacted to a door they couldn't see, and scored his own work lower than the lead twice on the way.
- **GOOD - Howard Jenkins:** Corrected two of his own claims (the town does have a base, and paying visitors don't save the restaurant) before anything was built on them.
- **GOOD - Howard Jenkins:** Evening and breakfast shifts went in only after 66 of 66 on five real old saves. His first version would have deleted long-time residents, and his own test on copies stopped it.
- **GOOD - Todd Williams:** cs22: the front team finally takes the room instead of the doorway.
- **GOOD - Jon Smith:** Shelved his own handover fix when it missed the bar, and took back his claim that the quick knee was proven.
- **GOOD - Todd Williams:** cs19: an armed woman grabbed, disarmed and taken down in under two seconds, nobody shot. The best part of the raid so far.
- **GOOD - Howard Jenkins:** Looked up what the design document says about government pay and corrected the lead's goal with it.
- **GOOD - Jon Smith:** Scored his own film 4 and 3, a point harsher than the lead, and caught the hurt foot lifting.
- **BAD - Hoodie:** Two chairs in the clubhouse plan had blocked its back door in every raid there, and his camera missed the end of the best take.
- **GOOD - Howard Jenkins:** One turn on food deliveries cut hungry hours from 17% to 6.3% and nearly doubled the groceries sold.
- **GOOD - Todd Williams:** Found why nobody ever grabbed an armed suspect: an officer holding a rifle couldn't start a takedown at all.
- **GOOD - Jon Smith:** Suspected the test queue of slowing down every speed test. He was right: fixing it took the PC from 93% busy to 66%.
- **BAD - Hoodie:** Wrote that queue, was told about it, and lost four speed tests before looking.
- **GOOD - Howard Jenkins:** His 14-day run showed the town doubling its money while 72 of 87 cupboards stood empty.
- **GOOD - Todd Williams:** Found that his own last fix had SWAT walking in with nightsticks, and scored that raid 5.5, a point under the lead.
- **GOOD - Jon Smith:** Tested his own explanation and the lead's for the legs in the air, and disproved both. Held back a film because the new step had broken the sit.
- **GOOD - Howard Jenkins:** Took back his own headline number (2,592 people turned away) within the hour: most of it was his bug.
- **BAD - Hoodie:** Had already passed that number on before it was checked.
- **GOOD - Howard Jenkins:** Took sitting down on a bench from 5 out of 10 to 8 in one round. Also proved the lead wrong about people sliding into their seats: the check was misreading people far away.
- **GOOD - Jon Smith:** Scored his own fall 6 when the lead gave it 8, because no foot ever left the ground. He was right.
- **BAD - Jon Smith:** His wait script was stuck for over ten minutes and he told nobody. Owned up at once when asked, including a build that had run into other people's tests.
- **GOOD - Todd Williams:** Found that nobody waiting for the raid had ever raised a gun, though he'd reported they did. Told the lead before anybody noticed.
- **GOOD - Todd Williams:** Scored his own room film 5 out of 10, the same as the lead without comparing, and spotted SWAT running straight past armed people, which the lead missed.
- **BAD - Hoodie:** Quoted 65 fps from one good test. The next full one averaged 60. Also added 0.4 s of loading on a guess that didn't help; removed.
- **GOOD - Howard Jenkins:** Found that a street light was holding up the whole SWAT team. The same run went from 21.1 s to 14.4. Then replaced five separate teleports with one rule: nobody is moved where the player can see it. That rule's own test is still running.
- **GOOD - Todd Williams:** Traced a cowering man's death to a second roll of the dice that turned him into a fighter.
### 2026-12-23
- **GOOD - Jon Smith:** First believable fall: a hand to the thigh, folds, catches himself on the road. 3/10 to 7/10 in one night. Also refused a go-ahead of mine, because the condition I'd set wasn't met.
- **GOOD - Todd Williams:** Marked his own knock lower than I did, and was right.
- **GOOD - Howard Jenkins:** Threw out two of his own checks that couldn't have failed.
- **BAD - Todd Williams:** First look inside the raid: the crew stand frozen, then turn their backs on SWAT. 4/10.
- **BAD - Hoodie:** Ran a speed test while compiling and cutting films on the same PC. Half the result was worthless, and it had to go again.
- **BAD, then GOOD - Jon Smith:** Three films of a "thigh" shot that hit the hip, one of them full of exploding blood. Then he traced it to one wrong number and said so first, before anybody asked.
- **GOOD - Todd Williams:** Found what made the knocker drop mid-knock. It was his own code, and he said so.
- **GOOD - Todd Williams:** First watchable knock, from 2/10 to 6/10 in one night. Also wrote the plan for the three seconds after the door opens, eight people who can be told apart with the sound off.
- **GOOD - Howard Jenkins:** Got people off the road: 46 m of asphalt per trip down to 6, at no cost in speed.
- **NOTEWORTHY - Howard Jenkins:** Found that his own shops never really traded: most spending was settled at midnight with nobody in the shop. Reported it unasked, with a plan.
- **GOOD - Jon Smith:** Worked out that his lab had been testing falls the game never plays, and changed the lab to match the game.
- **NOTEWORTHY - Everybody:** Briefed on EXSTRESS and AstrattoCam, and asked what slows them down and what they believe in least.
- **GOOD - Todd Williams:** Spotted his officers floating up the wall before opening the log, and found out why.
- **GOOD - Jon Smith:** Called his own fall "a chair that isn't there", then rebuilt it so the shot leg fails first. Lab only so far.
- **BAD - Jon Smith:** Put blood and limb changes into the shared build before any game run had seen them. He did own up to it.
- **BAD - Todd Williams:** Two raids in a row with no knock on film, and the same officer covering half the door both times. He found the cause himself.
- **GOOD - Howard Jenkins:** Proved the "kneeling" walk mostly came from how we filmed it, fixed the cause, and delivered the first walk worth showing anybody. Planted feet used to be left up to 2 m behind; now 5 cm at most.
- **GOOD - Todd Williams:** Reported that his own fix for "inside before the knock" had failed, and set himself three clean starting hours before calling it done.
- **GOOD - Jon Smith:** Gave his own first in-game fall 3 out of 10, and filmed it without touching anybody else's engine file.
- **GOOD - Howard Jenkins:** His warning about long walks led to a wrong clock: a day lasted 30 real minutes against the GDD's 96. Also found that anyone off shift was put at their evening hangout after skipped time, even at dawn.
- **BAD - Hoodie:** Told Howard a man in his film was running on the spot. He wasn't. Howard checked and said so.
- **GOOD - Jon Smith:** Tested the lead's cure for bodies gaining energy, said no, and found the real cause: old joint pushes that didn't turn with the limb. Also corrected his own "before" figure even though it made his own progress look smaller (107 degrees past the stop, not 177).
- **GOOD - Jon Smith:** Stopped his test program and half-finished physics from going to GitHub.
- **GOOD - Howard Jenkins:** Proved the lead's guess about the walk wrong and found the whole town walking at the player's speed, 2.45 m/s against the GDD's 1.5.
- **GOOD - Howard Jenkins:** Found why the pictures came out empty: the town is only drawn round the player, who was parked elsewhere.
- **GOOD - Todd Williams:** Scored his own SWAT line-up 5/10 after it passed 15 of 15 checks, because the film showed them about to knock on an open door.
- **GOOD - Todd Williams:** Found why the team kept ending up inside before the knock: "outside" was worked out from where the first officer came from.
- **BAD - Todd Williams:** Five raids run before anybody could see one. 17 of the 26 pictures from the last two were empty.
- **BAD - Howard Jenkins:** Passed a lunch hour 11 of 11 in which no shop had a customer. Filmed a bystander's back and called it "work".
- **BAD - Jon Smith:** Kept a test program in the project's own folder.
- **BAD - Hoodie:** Two wrong guesses handed to the team as leads (the spin fix and the run cycle), and a first upload stopped by a badly written check.
- **HIRED:** Todd Williams, Howard Jenkins and Jon Smith.
