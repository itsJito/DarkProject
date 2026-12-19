# Alpha 0.0.1.8 - A Lot to Unpack (in development)

Developer: Shadow

The alley contact has a longer price list.

## New Features

### Items
- Added a supplier list where players can now negotiate before committing cash
- Added a timed order tray where players can now adjust quantities before confirming a sale
- Added Weed, Pills, Acid, Ecstasy, Cocaine and Heroin to the dealer network
- Added loose and sealed models that now change with quantity and quality

### Clothing
- Added Candy Velour Zip Hoodie for $60
- Added Mixtape Ringer Tee for $28
- Added Varsity Tipped Polo for $38
- Added Overtime 07 Jersey for $45
- Added Static Stripe Henley for $36
- Added Backstage Layered Tee for $34
- Added Sunburst Baby Tee for $25
- Added Boardwalk Plaid Shirt for $42
- Added Candy Velour Track Pants for $48
- Added Afterparty Bootcut Jeans for $54
- Added Freight Cargo Shorts for $39
- Added Halfpipe Baggy Jeans for $52
- Added Feedback Skinny Jeans for $46
- Added Tour Distressed Jeans for $55
- Added Seaside Cuffed Capris for $35
- Added Lodge Fleece Boots for $65
- Added Court Two-Tone High-Tops for $58
- Added Checker Slip-Ons for $34
- Added Kickflip Skate Shoes for $49
- Added Replay Canvas Sneakers for $38

## Changes

### Gameplay
- Changed package storage so bulk lots now use two cells and large cases use four
- Removed the separate carry limit and hidden lining offer now that inventory space determines capacity
- Changed dealer purchases so players now need Pocket Cash even for large orders
- Changed daily prices so quotes now expire at midnight
- Changed handling so players can now unpack, reseal or use items from inventory
- Added rolling so players can now use the smoking controls after the roll
- Added six different screen effects and stronger gestures after repeated use
- Changed rolled Weed so the effect starts when the player inhales
- Added folded seams, new seals and highlights to drug models
- Refined hairlines, scalp shading, beard tips and moustaches

### NPCs
- Changed working dogs so their nose follows the trail even off camera
- Added distracted replies and distinct movements for intoxicated residents
- Added waves, nods, shrugs and warnings when residents answer the player
- Added greetings that now reflect nearby pets, activities, weather and recent apologies
- Changed residents so they now distinguish what they heard from what they saw
- Changed medics so they now pause body collection when shots break out nearby
- Fixed an on-duty reply interrupting a medic greeting and improved ambulance crew regrouping
- Added dealer reactions to nearby Police and sold-out stock
- Changed completed customer orders so players can now earn trust once per customer per day
- Changed handovers so the buyer now takes the package while the seller takes cash

## Technical Changes
- Added `unlockall drugs` to give one sealed package of each missing drug when there is room
- Included all 20 new garments in `unlockall clothes`

### Items
- Changed stacks so different grades and open packages now stay separate

## Fixed Bugs

### NPCs
- AE-18005 - Fixed a bug where jailed residents kept their street outfits on
- AE-18006 - Fixed a bug where stolen clothing returned to the player after booking
- AE-18004 - Fixed a bug where ambient chatter could drown out a direct reply
- AE-18002 - Fixed a crash when a dealer preview finished loading
- AE-18003 - Fixed a bug where a full evidence locker could destroy seized property
- AE-18001 - Fixed a bug where witnesses remembered a deal but could not report it through their usual routine

# Alpha 0.0.1.7 - Off the Leash

Developer: Shadow

The night shift has a few new faces.

## New Features

### Gameplay

- Added shared activities at 26 types of objects where players and residents can now rest, read, check directions, tell the time or look around
- Added damage reports so players and residents can now flag damaged street fixtures for priority repairs
- Added new arrivals who now fill population vacancies after permanent deaths

### NPCs

- Added Italian and Sicilian names for newly generated Family associates
- Added a selection of hairstyles, hair colours and complexions for the Family
- Added Family dialogue that now changes with drawn weapons, witnessed crimes, insults and repeated greetings
- Added Police, SWAT and Military lines that now change with the situation
- Added department introductions so officers now identify their department during building callouts

## Changes

### NPCs

- Changed how Police dogs move so their paws now follow different rhythms when walking, trotting and running
- Changed Police dogs so they now turn faster and lower their heads while tracking
- Changed officers so they can now approach and disarm a stationary wanted suspect who keeps a gun lowered
- Changed the mix of new patrol and tactical officers so each now has a 90% chance of being male

## Technical Changes

### Gameplay

- Changed new profiles to now keep their own roster of patrol and tactical officers across saves

## Fixed Bugs

### NPCs

- AE-00926 - Fixed bug where officers could keep a scene assignment after finishing their investigation
- AE-00927 - Fixed bug where Police dogs could bite through a closed barrier
- AE-00928 - Fixed bug where a shot between a dog's legs could hit its body
- AE-00929 - Fixed bug where SWAT could announce a warrant without having one
- AE-00930 - Fixed bug where a handler could keep pursuing a dog that had died or disappeared

# Alpha 0.0.1.6 - Shore Leave

Developer: Shadow

The beach is getting some use.

## New Features

### NPCs

- Added leisure activities so residents can now read, drink water, smoke and sunbathe
- Added tourist activities so visitors can now check a map and take selfies
- Added Inez Vega, a street photographer at the plaza fountain
- Added masculine and feminine voices with neutral, projected, warm and gravelly variations
- Added patrol stops where officers check in with dispatch, scan the street or speak to pedestrians
- Added Construction Workers who collect supplies, repair damage and earn city wages

### Gameplay

- Added breakable streetlights, lamp posts, traffic and pedestrian signals, bus stops, parking meters, signs, news boxes, phone booths, bins, trash cans, dumpsters and road barriers
- Added wooden, garden, chain-link and metal fences with different ways to break
- Added hydrants that spray water and lift people when knocked over
- Added `unlockall weapons` for the Gunstore Locker and `unlockall clothes` for the wardrobe

### Items

- Added Sphynx, Wolfe and Gazelle packs that each hold 12 cigarettes
- Added a Smoke action that now costs one health per second while you hold Interact
- Added a Put out action so players can now stop early

## Changes

### NPCs

- Changed patrols so officers leave their seats and put away leisure activities
- Changed EMS crews to regroup on the approach to a patient
- Changed Police uniforms to show department initials and county colors
- Changed how dogs and cats place their paws and follow their owners

### Gameplay

- Changed how metal street fixtures dent and bend at the point of impact
- Changed curb placement to leave space between fixtures
- Changed body searches so tapping Interact takes cash and holding it searches items
- Changed taking clothes to put the outfit on immediately and show a different inventory icon
- Changed how people brace for impacts and regain their balance
- Changed mist and smoke to move with the wind
- Changed the coast so swimmers now rise and fall with the swell

## Technical Changes

### NPCs

- Added checks for civilian murder reports, police scene clearance, repairs, loot and hydrant pressure
- Added repeatable Sydney fall comparisons and motion checks for the first step
- Added letter-by-letter speech bubbles with synthesized voices and matching mouth movement

## Fixed Bugs

### Gameplay

- Fixed broken streetlamps continuing to shine
- Fixed missing hover sounds on title and pause menu options

### NPCs

- Fixed a sudden ankle snap when a shuffle turned into a walk
- Fixed raised phones staying up after a conversation moved on

# Alpha 0.0.1.5 - "No Thanks, Officer"

Developer: Hoodie

### Development preview

You can now tell a Policeman where to put his fine. Once.

## New Features

### Gameplay
- Added refusing a fine. The Police now let you go and the fine stays on your record. Refuse another before paying and they will arrest you

## Changes

### Gameplay
- Changed Police searches so they now last 30 seconds for each star
- Changed heat so it now keeps showing what the Police know about you

### NPC's
- Changed how soldiers fight so they now form a firing line on one side of the suspect

## Fixed Bugs

### Gameplay
- AE-00920 - Fixed bug where the game could crash when a visitor left town in the middle of an activity
- AE-00921 - Fixed bug where heat icons could show the wrong color or disappear

### NPC's
- AE-00922 - Fixed bug where dogs could attack players standing near them
- AE-00923 - Fixed bug where soldiers could take too long to reach a suspect at six stars and then hold their fire
- AE-00924 - Fixed bug where soldiers walking back to base could ignore a new emergency
- AE-00925 - Fixed bug where soldiers could turn on the Police after being hit by a stray shot

# Alpha 0.0.1.4 - "House Calls"

Developer: Shadow

### Development preview

Tropica's lifeguards have their work cut out for them.

## New Features

### Blocks
- Added a sandy shoreline where the island meets the ocean

### NPC's
- Added phone stops where residents can now check messages or frame a picture
- Added meeting spots where neighbours can now stop for a chat
- Added covered stops where residents can now wait out the rain
- Added pet walks for residents in new games

### Gameplay
- Added ocean swimming so players can now wade out from the beach and dive offshore
- Added Sharks that now circle swimmers who venture too far from shore
- Added a struggle when a Shark grabs you. Players can now tap Interact repeatedly to escape before it comes back
- Added Shark attacks on residents who swim too far out
- Added local blood clouds that now spread in water and fade over time

## Changes

### Gameplay
- Changed bleeding so deeper wounds now leave a stronger trail
- Changed wet blood so it now darkens fabric around the impact
- Changed clothing shops so each tab now remembers your selection and shows the price with tax
- Changed simple assault so it now starts at one star
- Changed firearm sounds so each of the 27 guns now has separate regular and suppressed mixes
- Changed rain so shorter streaks now follow gusts and splashes stay on the pavement as you move
- Changed the Tropica sky so clear days now have less haze along the horizon
- Changed the ocean so waves now travel with the prevailing wind
- Changed how plants bend so they now settle in still air
- Changed how waves respond to gusts so the sea now takes longer to calm down

### NPC's
- Changed how SWAT handles a blocked search. An officer now has to reach an interior door to force it open

## Technical Changes

### Gameplay
- Changed saves so wounds and blood in the water now survive a reload
- Changed how medics track treatment so saves now retain time spent caring for the patient

## Fixed Bugs

### NPC's
- AE-00907 - Fixed bug where medics could finish treatment by spending time away from a patient
- AE-00908 - Fixed bug where a stalled search could unlock unrelated service doors
- AE-00909 - Fixed bug where Police could skip the wrong room when searching a building
- AE-00910 - Fixed bug where confirming simple assault could raise the response to two stars
- AE-00912 - Fixed bug where a burglar could spend the entire alarm delay trying to reach a keypad through a wall
- AE-00913 - Fixed bug where a medic stepping aside could restart the wait for Police clearance
- AE-00918 - Fixed bug where a resident could try to stand inside the fountain
- AE-00919 - Fixed bug where a Policeman could start an arrest conversation without a bounty or an open case

### Gameplay
- AE-00911 - Fixed bug where holding Target after a fight could keep KLASP disabled
- AE-00914 - Fixed bug where wounds could keep pulsing after death
- AE-00915 - Fixed bug where current ripples could appear away from the flowing water
- AE-00916 - Fixed bug where a stationary mouse could take over keyboard selection on the title screen
- AE-00917 - Fixed bug where leaving Settings could lose the selected pause menu row

# Alpha 0.0.1.3 - "Hands On"

Developer: Hoodie

Fistfights have rules now, and the Police finally use their cuffs.

## New Features

### Gameplay
- Added balance to fistfights. Clean hits knock it down, and running out of it puts you on the ground
- Added parries. Raise your guard right as a punch lands to knock it aside and earn a counter
- Added evades. Tap Guard while moving to slip a punch or step back from it
- Added openers. Attacking someone you're talking to now throws a slap or a push instead of a punch
- Added tackles. Grapple while running at someone to take them down
- Added reversals. When held, Grapple gives you one shot at turning the hold around
- Added a stamina and balance display while fighting
- Added Heat. When the Police lose your trail they remember the tier you were at for an hour per star, shown as red stars, or black and red if they never got a good look at you

### NPC's
- Added fighting styles for residents. Some brawl wildly, some keep their guard up, some go straight for a grab
- Added hands-on arrests from fights. Officers now take hold of a beaten, exhausted or fleeing suspect instead of continuing to hit them

## Changes

### Gameplay
- Changed fistfight controls: E is a heavy attack, R is Guard, G is Grapple and Ctrl changes position in a hold
- Changed every punch and kick so it now costs stamina the moment it's thrown, even if it misses
- Changed missed punches so they now leave you open a little longer
- Changed guarding so it now lets a portion of each hit through
- Changed holds so they now break apart after two seconds unless a takedown is under way
- Changed holds so keeping your guard up for a full second now breaks free
- Changed running attacks into a shove
- Changed the Posh, Swagger, Masculine and Feminine walks so they now look more natural

### NPC's
- Changed Police at one star so Officers now come in for the arrest instead of using the Baton
- Changed Police so Officers now arrest residents they're fighting once they've worn them down
- Changed Police so a suspect knocked out in front of an Officer is now cuffed where they lie
- Changed Police so Officers now call EMS and stand guard over a downed suspect
- Changed SWAT so it now only deploys to an emergency with an actual suspect in contact
- Changed residents in a fistfight so they now defend themselves with parries, guards and slips, and cautious fighters now keep their guard up between exchanges
- Changed untrained residents so they now cover up or back away after taking a punch
- Changed six stars so the search running out never lowers it
- Changed responding Officers so they now spread out around a scene instead of arriving in a pile
- Changed EMS crews so they now wait at the hospital between calls

## Technical Changes

### Gameplay
- Changed saved controls so broken key bindings are now repaired when the game loads

## Fixed Bugs

### NPC's
- AE-00889 - Fixed bug where Police never tried to arrest or subdue the player
- AE-00890 - Fixed bug where Police never tried to arrest residents close enough to grab
- AE-00891 - Fixed bug where Police could revive a suspect they had killed just to arrest them
- AE-00892 - Fixed bug where EMS could revive people who had been shot in the head or decapitated
- AE-00893 - Fixed bug where Officers called for every unit at the sight of a single body
- AE-00894 - Fixed bug where SWAT was dispatched to a single body with no suspect
- AE-00895 - Fixed bug where Police and SWAT attacked their own K9
- AE-00896 - Fixed bug where residents noticed a weapon drawn behind their back

### Gameplay
- AE-00897 - Fixed bug where the wanted level didn't clear after dying or being booked
- AE-00898 - Fixed bug where Crouch stopped working on Left Control
- AE-00899 - Fixed bug where fast punches could pass straight through an opponent
- AE-00900 - Fixed bug where residents in a fistfight could switch to the old weapon swing mid-fight
- AE-00901 - Fixed bug where residents in a fistfight never raised their guard
- AE-00902 - Fixed bug where takedowns in a hold no longer went the way you pushed
- AE-00903 - Fixed bug where a fistfight could crash the game when a hit pulled someone new into it
- AE-00904 - Fixed bug where pushes never counted as connecting
- AE-00905 - Fixed bug where a fighter could end up standing on top of the person they were grappling
- AE-00906 - Fixed bug where Officers could still punch a one-star suspect while moving in to arrest them

# Alpha 0.0.1.2 preview - "Hold the Line"

Developer: Shadow

A busy night now puts more of the hospital roster to work.

## New Features

### NPC's
- Added birds, cats and dogs to the city's starting population
- Added Police K9 teams that can now follow a scent trail during a search

## Changes

### NPC's
- Changed EMS dispatch so the nearest available crew leader can now answer a call
- Changed Police dogs so handlers now call them back when Officers take control of an arrest
- Changed EMS partners so they now follow the person carrying a body to the hospital
- Changed medics so they now try another side of the patient when a crowd blocks their approach

### Gameplay
- Changed unarmed residents so they now step close enough to trade punches
- Changed timed guards so a compatible light counter now takes priority against the same opponent
- Changed lockpicking so being restrained now closes the lock window

## Technical Changes

### Gameplay
- Changed saves so treatment already underway now keeps its progress and the kit already used
- Changed Police records so the reporting Officer now stays linked to the medical scene after loading

## Fixed Bugs

### NPC's
- AE-00882 - Fixed bug where sending a Police dog could crash the game
- AE-00883 - Fixed bug where a crew stopped treating a patient after using the hospital's last trauma kit
- AE-00884 - Fixed bug where a blocked route could leave a body assigned to the same crew indefinitely
- AE-00885 - Fixed bug where a Police dog was counted as livestock

### Gameplay
- AE-00886 - Fixed bug where assisting Officers stayed in the way after a group arrest was resisted
- AE-00887 - Fixed bug where someone falling immediately after a move could land back at their previous location
- AE-00888 - Fixed bug where a local Officer taking over a stop before the radio call went unrecorded

# Alpha 0.0.1.0 - "Boots on the Ground"

Developer: Hoodie

The Military finally leaves the base with something in its hands.

## New Features

### NPC's
- Added Military field kit so deployed Soldiers now draw a rifle, spare rounds, a helmet and a plate carrier from the base armory and hand them back on return
- Added Military fire teams so Soldiers now advance on your last known position in pairs, one pair covering while the other moves, while the rest hold a ring around the area
- Added Soldiers who now call out contact, open fire on an armed or violent suspect and hold anyone else at gunpoint until the Police arrive to make the arrest
- Added the Berserker, an armed person who attacks whoever is nearest until stopped
- Added bloody footprints, so anyone who walks through blood now leaves a trail for a few steps
- Added new Police leads so investigators now follow footprint trails, test blood that is not the victim's and request the victim's phone records
- Added stolen goods checks so property seized at an arrest can now tie you to the theft it came from
- Added Police stops so Officers now ask about a fresh wound after a nearby assault, or about shoes that match prints from a scene
- Added Officers who now drop hints in passing when a witness has placed you near a crime, and come back if your story does not add up
- Improved Officer small talk, so two Officers who get talking about a case now stop and face each other while they speak
- Added bank checks so a large deposit soon after a theft you are suspected of now counts against you
- Added scene reactions so people who come across blood now grow uneasy, back away and call the Police, or panic and run when it looks like a massacre
- Added five different ways of walking for every kind of person in the city
- Added life on the Military Base, where Soldiers now guard the gate, patrol the fence, drill, work the yard, eat together and sleep in the barracks
- Added Muggers who now walk up to you on quiet streets at night, knife out, and demand every dollar you are carrying
- Added Police pursuit of residents, so Officers now search for, chase, fight and arrest people who commit crimes the same way they do you
- Added wanted levels for residents, shown over their heads and when you talk to them if you work for the Police
- Added active shooter response, so every nearby Officer now rushes to a gunman, calls it in and engages without stopping to talk
- Added first aid by Officers, who now treat a suspect they have brought down before cuffing them
- Added a chain of command, so Police now defer to SWAT and SWAT to the Military: the senior force on scene gives the commands, makes the takedown and takes the building, while the others hold the perimeter
- Added building searches by force: Police knock and announce, search in pairs and call SWAT to a locked door; SWAT stack up, announce, ram the door and clear two to a room with one watching the entrance; Soldiers blow a barred door without warning, clear fast and post a guard when the building is secure
- Added phone calls to the Police, so witnesses in the city now call a crime in from where they stand instead of walking off to find an Officer
- Added a new arrest: the Officer grabs you from behind and you can mash F to fight the hold. Break free and you run with an extra star; give in and the cuffs go on
- Added contextual arrests, so how an Officer takes someone down now depends on where it happens and which way they come in from: shoved against a wall, bent over a counter, tackled to the ground, dived on while running, disarmed with an arm lock, put on their knees, piled on by several Officers, held an arm apiece by two, turned around, or calmly cuffed where they stand
- Improved takedowns to the ground, which are now real physical falls that land differently every time before the Officer rolls you onto your front
- Changed the pause menu to a new design that slides in from the side, with its own opening and closing sounds that the menu moves in time with
- Added a sound when you log in, and the world now fades in from black with it
- Added death music that plays when you die
- Added a new sound for gaining a wanted star, a heat identifier, a warrant or being seen or reported by the Police
- Added a "HEAT" label that briefly appears beside the red Heat star when the Police stop actively looking for you
- Improved breaking free of an arrest, which now physically throws the Officers off you, knocking them over if they were on top of you
- Improved how arrest holds look, with bodies slammed into walls and counters, struggling in uneven heaves and breathing hard while held
- Added the same arrests for everyone else the Police take in, who now fight it if they ran or fought and are brought back to their feet before being walked away
- Added escorts, so anyone the Police arrest is now cuffed where they stand and walked to a cell at the station, one prisoner to a cell while there is room
- Added flashbangs and grenades to building entries, so SWAT now throw a flashbang in ahead of the first man and Soldiers throw a grenade into a room where only the suspect could be caught
- Added commands for people found inside a building being searched, so they are now told to put their hands up and sent outside to the Officers at the door
- Added idle stances for every kind of person, so Officers now rest a hand on their belt or speak into their radio, SWAT stand at parade rest, clerks fold their hands and people blow into their hands when it is freezing
- Added area searches, so when Officers lose an armed or dangerous suspect they now spread out and search the area in widening circles instead of giving up at the last place they saw them
- Added radio calls from Officers under fire, so an Officer now calls in whoever is shooting at them, even with their last words
- Added Union representation, so a Shop Steward now takes members' unpaid wages to the employer before any walkout is called, and a business that can pay settles there and then
- Added two new ways for people to stand around: hands in their pockets, or glancing at their phone
- Added Officers who now chat about open cases when they are standing around together, and anything you overhear is what the Police really know
- Added a proper olive combat helmet for Soldiers, with a cloth cover, band and chin strap, instead of a SWAT helmet
- Added description matching, so Officers who pass someone fitting a witness's description of a wanted person now take a long look, call out and stop them, and a change of clothes or a mask genuinely helps
- Added Officers who now hold fire when a partner or a bystander is in the way, call for them to move and step aside for a clear shot
- Added a camera that swings round to show your arrest side-on, so you see the hold instead of the back of an Officer, and gives control straight back if you move it yourself

### Gameplay
- Added quick-time events, which always use F
- Added new interface sounds for opening the map and pause menu, switching tabs, picking from lists, moving items in your inventory, text messages and a phone that keeps ringing until you answer
- Added city spawns to the developer console so you can now spawn Civilians, Tourists, Vagrants, Police, SWAT, Medics, Soldiers, Mafia, Hustlers, Muggers and Berserkers
- Added "give allclothes" to the developer console, which puts one of every garment in your wardrobe
- Added a new main menu with the town's skyline at night behind it
- Added random events, starting with the mugging, where you can hand over your cash, refuse, or handle it any other way you like
- Added Rob to the options when you hold someone at gunpoint, and depending on who they are they now hand over their cash, run or fight back
- Added cash to everyone's pockets, so robbing someone now gets you exactly what they were carrying
- Added "event" and "records" to the developer console

### Items
- Added map icons for apartment buildings and for property owned by someone else

## Changes

### NPC's
- Changed SWAT and Military helmets so they now sit over the head as real helmets instead of looking like caps
- Changed conversations so every person in the city now offers the same small talk, compliment and insult choices, including people who have just arrived
- Changed visitors so they now move on from place to place instead of spending their whole visit at one door
- Changed the number of people out and about so streets now hold more than twice as many pedestrians by day and twice as many at night

### Gameplay
- Changed phone contact pictures so faces now read clearly at contact-list size
- Changed the minimap so property for sale now shows its price and property owned by someone else shows who owns it
- Changed the wanted stars to new icons that now show whether the Police are responding, chasing you, have lost sight of you or do not know who you are
- Changed the heat icons to new icons, with the six clothing icons now combined into one outfit icon and a new weapon icon
- Changed the Gangster walk's name to Masculine
- Changed searching a body so it now also takes the cash they were carrying
- Changed Police, SWAT and Soldiers so they now get to cover before returning fire at someone who is shooting
- Changed Police, SWAT and Soldiers so they now check who is behind their target before firing and hold the shot if a bystander could be hit
- Changed Officers so a suspect who turns on them mid-chase is subdued rather than chased down and killed
- Changed the wanted stars over a resident's head so they are larger up close and sit on a dark backing that reads against any background
- Changed the Full Goatee and Horseshoe so they sit close to the face instead of standing off it like a box

## Technical Changes

### Gameplay
- Removed the old fantasy conversation lines that could still appear when talking to some people

## Fixed Bugs

### NPC's
- AE-00812 - Fixed bug where Soldiers stood in a ring without weapons during the highest wanted level
- AE-00813 - Fixed bug where a Soldier who started fighting was sent back to base mid-fight
- AE-00814 - Fixed bug where newly arrived people could not be insulted or complimented
- AE-00815 - Fixed bug where the developer spawn list only offered old fantasy characters
- AE-00817 - Fixed bug where parts of the city felt like a ghost town
- AE-00819 - Fixed bug where Police never learned what round was taken out of a shooting victim
- AE-00820 - Fixed bug where screams at a crime scene did not send nearby people running
- AE-00822 - Fixed bug where Muggers came back to life a minute after being killed
- AE-00823 - Fixed bug where most people in the city carried no cash at all
- AE-00824 - Fixed bug where Officers could shoot bystanders standing near or behind a gunman
- AE-00825 - Fixed bug where the Police gave up on a suspect they had knocked down, treating them as dead
- AE-00826 - Fixed bug where a Soldier or Mafia member putting a gun away with a full pack made the gun disappear
- AE-00827 - Fixed bug where someone confronting you could suddenly stop mid-sentence to pass on gossip
- AE-00828 - Fixed bug where insulting someone to their face made them walk off and come back later instead of reacting there and then
- AE-00829 - Fixed bug where people could briefly fail to see you, or see you through a wall, right after you were moved somewhere
- AE-00833 - Fixed bug where Officers could shoot a wounded bystander lying on the ground next to a gunman
- AE-00834 - Fixed bug where an Officer kept swinging a nightstick at someone stabbing them until they died
- AE-00835 - Fixed bug where Soldiers arriving at six stars would not search a building SWAT had already been through
- AE-00836 - Fixed bug where everyone arrested in town was put into the same jail cell
- AE-00837 - Fixed bug where members of an armed gang ran and hid from their own friend after he shot at an Officer
- AE-00838 - Fixed bug where Officers did nothing about a resident shooting at them unless a witness reported it first
- AE-00839 - Fixed bug where an Officer cuffing you kept their gun in their hand
- AE-00840 - Fixed bug where a fistfight in the street could end with someone beaten to death
- AE-00841 - Fixed bug where a gang member called the Police on their own crew
- AE-00842 - Fixed bug where prisoners being walked to a cell got stuck at the locked cell block door
- AE-00846 - Fixed bug where residents opening a door could close their hand on the air beside the handle
- AE-00847 - Fixed bug where an Officer standing beside a door kept it held open for good
- AE-00848 - Fixed bug where Officers arresting someone wrapped their arms around the person's chest instead of taking hold of their arm and shoulder
- AE-00849 - Fixed bug where a second Officer joining an arrest from a few steps away stood still and gripped the air
- AE-00850 - Fixed bug where a gunman ran screaming from the scene of their own shooting as if they were a bystander
- AE-00851 - Fixed bug where a held or handcuffed person's arms went through their chest instead of behind their back
- AE-00852 - Fixed bug where a person held by an Officer could turn their head right around to look over their own shoulder
- AE-00853 - Fixed bug where Officers fired through their own partners and bystanders to hit a suspect
- AE-00854 - Fixed bug where an Officer's missed shots counted as vandalism, getting them treated as a suspect
- AE-00855 - Fixed bug where Officers searching for a suspect who got away stood still at the first spot instead of spreading out
- AE-00856 - Fixed bug where the Union skipped talking to an employer about new unpaid wages and called a strike straight away
- AE-00857 - Fixed bug where people who ran from a shooting could get stuck hiding in place for good
- AE-00858 - Fixed bug where finishing a sentence wiped crimes committed while serving it
- AE-00859 - Fixed bug where Officers stopped talking among themselves after loading an earlier save
- AE-00860 - Fixed bug where people who had reached where they were going could still act as if their way was blocked
- AE-00861 - Fixed bug where escaping from jail could be mixed up with an old closed case, so nobody came looking for you
- AE-00862 - Fixed bug where the Family could not get into the office and storeroom of their own Social Club, leaving members stuck at the doors
- AE-00863 - Fixed bug where a roommate kept trying to go home to your old place after you moved out or sold it
- AE-00864 - Fixed bug where Officers stood next to a suspect they had knocked down without cuffing them, until the suspect got back up and left
- AE-00865 - Fixed bug where the hospital Medic walked into active gunfights to revive people, putting downed shooters back into the fight
- AE-00866 - Fixed bug where People's hands sometimes stopped just short of a door handle that was close by and off to one side
- AE-00867 - Fixed bug where Residents who share a house could not get through their own front door at night and stood outside it
- AE-00868 - Fixed bug where an Officer keeping onlookers back could be handed the evidence work and never finish it, because they stayed out at the tape
- AE-00869 - Fixed bug where Police sometimes fired just as a fleeing bystander ran across their line of fire
- AE-00870 - Fixed bug where a suspect who gave up could walk away again because the Officer never got close enough to cuff them
- AE-00871 - Fixed bug where a suspect who surrendered kept getting attacked by the person they had hurt, and the Police ran from the scuffle instead of making the arrest
- AE-00872 - Fixed bug where a suspect who took down an Officer far from the station only had one Officer left chasing them; every available unit now responds
- AE-00873 - Fixed bug where hurt Officers ran away from a suspect who had already surrendered
- AE-00874 - Fixed bug where only one of several people shooting at an Officer was reported when the Officer went down
- AE-00875 - Fixed bug where a single EMS responder was sent for every body; Hospitals now run EMS crews of two, and several scenes can be handled at once
- AE-00876 - Fixed bug where a mass shooting got an EMS squad per body; casualties that happen together are now one scene that gets up to three crews
- AE-00877 - Fixed bug where Police at a scene never called for EMS; Officers now radio it in themselves
- AE-00878 - Fixed bug where EMS treating a patient knelt with their hands at the patient's hips instead of on the chest
- AE-00879 - Fixed bug where an EMS crew stopped working if one of its two medics went down
- AE-00880 - Fixed bug where switching off a building's alarm and cameras was never noticed; staff now find it, switch everything back on and call the Police
- AE-00881 - Fixed bug where breaking into a closed business never set off its alarm; armed alarms now have an entry delay before they go off
- AE-00843 - Fixed bug where prisoners being walked to the station stopped outside the front doors and were put in a cell from there
- AE-00844 - Fixed bug where people who had just been in a fight called the Police on the person they were fighting
- AE-00845 - Fixed bug where several prisoners brought in at once jammed the station doors

### Items
- AE-00821 - Fixed bug where the Military plate carrier had "SWAT" printed on the front and back
- AE-00830 - Fixed bug where items sold at the store counter could be duplicated when bought back
- AE-00831 - Fixed bug where items handed to you with a full inventory disappeared instead of dropping at your feet

### Gameplay
- AE-00816 - Fixed bug where faces on the phone looked see-through, showing the back of the head through the face
- AE-00818 - Fixed bug where the game still showed the previous version number
- AE-00832 - Fixed bug where trying to draw a gun or use the stash in custody said "Not in custody."

# Alpha 0.0.0.9 - "Room for Improvement"

Developer: Shadow

## New Features

### NPC's
- Added a SWAT radio call that now tells you when the team could not check every room

## Changes

### NPC's
- Changed case follow-ups so Officers wait until they can see you and speak to you up close
- Changed Police interviews so Officers now approach witnesses before asking what happened
- Changed standoffs so the Officer who spoke to you now follows up in person if you comply and remain in sight
- Changed crowd control so both Officers can now ask nearby residents to step back
- Changed visiting Officers so they now stay in touch while waiting for a local patrol to take over
- Changed routines so visitors and off-duty residents now seek shelter in heavy rain
- Changed leisure trips so residents now give staffed Police scenes more room
- Changed EMS calls so a Medic who spots a patient nearby can now leave the call location to help
- Changed Military recall so Soldiers now finish competing duties and walk back to their assigned posts
- Changed SWAT searches so Officers now revisit unchecked spaces after a lasting unlock and ignore brief staff access

### Gameplay
- Changed gunfire effects to a brief warm flash with smaller sparks and lighter drifting smoke

## Technical Changes

### NPC's
- Changed Military dispatch so more Soldiers now stay with their original call when a teammate becomes unavailable

## Fixed Bugs

### NPC's
- AE-00805 - Fixed bug where nearby residents could see behind them after turning away
- AE-00806 - Fixed bug where a stalled SWAT Officer could call a room clear from outside
- AE-00807 - Fixed bug where residents started every evening at the same destination
- AE-00808 - Fixed bug where a visiting Officer could walk away while you were putting your weapon away
- AE-00809 - Fixed bug where a Military recall could close while Soldiers were still on their way back
- AE-00810 - Fixed bug where residents could walk away before you could reply during a conversation

### Gameplay
- AE-00811 - Fixed bug where shelving blocked the General Store stockroom even after the door was unlocked

# Alpha 0.0.0.8 - "Grave Matters"

The dead stay put until someone comes for them, and someone always does.

## New Features

### NPC's
- Added EMS body collection so the hospital Medic now bags reported bodies, carries them back and cremates them
- Added four stages of decomposition so bodies left alone now darken over one in-game day and are then gone
- Added Police Officers who now compare notes with each other while working a crime scene
- Added ballistic evidence so pistols, rifles and shotguns now leave casings where they are fired and rounds can be recovered from victims, while revolvers keep their brass
- Added Police questioning so an Officer who has been told about a shooting and has seen you carrying the same kind of gun now stops you for a quiet word

### Blocks
- Added a crematory to the hospital with a cremation retort

### Gameplay
- Added five walking styles you can now choose at character creation: Regular, Gangster, Feminine, Swagger and Posh
- Added keypad entry at the ATM so you can now type any amount
- Added standoffs with the police, so officers now order you to lower a gun you point at them instead of shooting at once, surround you when there are several of them and try to tackle you before they ever open fire
- Added appraisals at the store counter, so the clerk now offers to buy things you own based on their condition and sells them on from a used goods shelf
- Added Family operations, so the Mafia now recruits willing residents, pays for supplies and fights independent operators for control of a district, which changes what dealers there charge
- Added the Adversary System, so people you have genuinely wronged now hold a grudge, seek you out on foot and confront you in their own words, and those you put down can come back scarred
- Added an Adversaries page to Contacts on your phone with a file on each adversary, showing their standing, earned titles, every grievance, the scars you have seen and where you last saw them
- Added rendered heads as contact pictures, so everyone in your phone, including your own card, now shows their actual face
- Added Apartment 3A, a top floor studio at the DevCity Apartments that can now be rented for $100 a week
- Added property titles so Apartment 2B ($2,500) and the storefront ($5,000) can now be bought outright from Checking and sold back
- Added weekly Bills for owned property, itemised by electricity, water, waste, upkeep and service charge, payable at the property manager
- Added your estimated net worth and the Bills on each property you own to Finances
- Added the County Sheriff's Office, whose Sheriff now personally leads five and six star pursuits while the Undersheriff keeps the county running
- Added corner transitions to cover so holding against the end of a wall now swings you round the corner or into the wall it meets, with the camera turning with you
- Added damage to bodies so they can now be shot, struck and blown apart, and enough damage takes a limb off

## Changes

### NPC's
- Changed the Mafia so every member now carries a pistol, drawn when a fight turns serious and holstered after
- Changed how people regard you so Disliked, Rival and Enemy are now separate standings
- Changed residents left down without help so they now die after 30 seconds, unless a Medic is already on the way
- Changed residents so they now react to how bad a scene is: a little blood is stared at, a body is reported and several fresh bodies or recent gunfire send them running
- Changed Police Officers so a grave scene now brings more Officers from further away
- Changed locals so many now walk with a sway, a swagger or a posh stride that suits their temperament
- Changed insults so residents now answer according to their temperament and the conversation ends
- Changed compliments so residents now answer in their own way and notice when you repeat yourself

### Gameplay
- Changed grenades so the blast now has a fireball, embers, flying dirt, a smoke column, a scorch mark and a flash of light
- Changed grenades so people who survive a close blast are now knocked off their feet
- Changed the ATM into a 2000s terminal with side keys beside the screen, a keypad, a card slot and a cash tray
- Changed calling EMS near a body so they now come to collect it
- Changed conversations so the town now carries on around you while you talk, and the person you are talking to stays with you
- Added a checkpoint sound that now plays when you reach a step of a task or finish one
- Added your own waypoint icon on the minimap and the map
- Changed every notice the game shows you so it now plays the new notification sound
- Changed the weapon pickup sound
- Changed clothing and skin so people are now painted in the same style as the town's buildings, with soft light from above, cool shadows and folds at the elbows, knees and waist

## Technical Changes

### Gameplay
- Changed saves so bodies now keep their decomposition stage, report and collection progress
- Changed saves so your walking style is now remembered

## Fixed Bugs

### NPC's
- AE-00795 - Fixed bug where insulting someone in conversation had no real reaction and reopened the conversation
- AE-00796 - Fixed bug where compliments could be repeated back to back for free regard
- AE-00804 - Fixed bug where the knife was described as a crafting tool and was worth almost nothing
- AE-00803 - Fixed bug where an adversary who started close by stopped a few steps short of you and never spoke
- AE-00802 - Fixed bug where visitors who had only heard about your crimes stayed in town for good, so no new visitors arrived
- AE-00801 - Fixed bug where residents running errands kept walking away when greeted, so you could not talk to them

### Gameplay
- AE-00797 - Fixed bug where bodies could not be shot, struck or dismembered
- AE-00798 - Fixed bug where a grenade did no damage if the thrower was no longer around
- AE-00799 - Fixed bug where the ATM's Eject Card label spilled outside its button
- AE-00800 - Fixed bug where everyone in town froze while a Police Officer questioned you and all moved again at once afterwards

# Alpha 0.0.0.7 - "Change of a Dress"

The diner now has a regular order from the station.

## New Features

### NPC's
- Added two donuts to each Police Officer's starting inventory
- Added closing remarks for Police and EMS when a call turns out to be a false alarm
- Added Military personnel who now join six-star emergencies on DevMap
- Added a population of 500 NPCs to DevMap
- Added Police warnings so you now have time to leave an active crime scene
- Added a separate obstruction charge if you stay after the final warning
- Added locals, tourists and vagrants who now arrive and leave outside the player's view
- Changed visitors who become involved in incidents so they now remain in town as residents

### Gameplay
- Added an Officer discount on food and drinks at the diner
- Added Emergency Services to Contacts so Police and EMS can now meet you where you placed the call
- Added a drawer you can now open at the General Store register
- Added up to five cash bundles worth at most $1,000 each that you can now grab one press at a time

### Items
- Added a $2 strawberry donut with pink icing and rainbow sprinkles that restores 1 HP and relieves 18% hunger
- Added Melee, Throwables and Unarmed to the wheel alongside all four firearm slots
- Added scrolling so you can now cycle through carried melee items and throwables

## Changes

### NPC's
- Refined eyes, noses, ears and hairlines on the player and residents
- Reshaped the pompadour and folded hood, and added stitching and pocket details to shirts
- Changed residents on a stroll so they now check for room to stand and can pick a shorter walk
- Changed residents so repeated navigation failures abandon an unreachable optional meal errand and return to their routine
- Changed residents who hit a blocked stroll so they choose another route instead of idling indefinitely

### Blocks
- Rebuilt street light posts and added frosted glass during the day
- Added merchandise displays to the ends of store shelves
- Added window sills, balconies, entrance canopies and striped awnings across DevCity
- Reworked plaza paving, sidewalk slabs, road markings, brick, glass, concrete, plaster and trees
- Changed checkout tills so you can now see the keys, receipt roll and scanner
- Changed beds so the headboard and footboard now have distinct panels
- Added raised signs above shop entrances
- Changed street lights so they now leave more room in front of doors
- Changed asphalt and road markings so streets now show more continuous paint
- Changed the General Store with a framed storefront, clearer checkout and shelves of packaged goods

### Gameplay
- Added separate hand movements for doors, ATM keys, control panels, the register drawer and cash bundles
- Changed cover movement to stop before gaps in the ground and low overhangs
- Kept conversation prompts at a steady width and moved disabled action explanations under the label
- Added a cover prompt that now shows when you are moving into position and which key lets you leave
- Changed Cash and Checking so balances now count up or down and the change fades away
- Changed active pursuits so they now lead to hospital recovery under guard and a return to the cell after booking, even when someone else dealt the final blow
- Changed pursuit responses so they now send the full five-person SWAT team from the nearest station
- Changed the General Store checkout so it now has a cash drawer, customer display, keypad, barcode scanner and receipt slot


### Items
- Changed the Pinstripe Suit so the collar and stripes now stand out in the shade
- Changed charcoal pinstripe suits so jackets and trousers now use matching fabric and stripe tones

## Technical Changes

### Gameplay
- Changed store saves so the drawer now remembers its contents and whether you left it open
- Changed the game version to Alpha 0.0.0.7
- Changed the ATM so it now has a period-style cabinet, phosphor screen, side selection keys, card reader, tactile keypad, receipt slot and cash shutter
- Changed ATM visits so they now open a green-phosphor 2004 terminal with account balances, transfer choices and keypad-style amount buttons
- Changed indoor lighting so it now keeps merchandise and people readable between ceiling lamps
- Changed custody release so it now cancels any remaining hospital guard return timer
- Removed obsolete RPG level metadata from character profiles


## Fixed Bugs

### NPC's
- AE-00791 - Fixed bug where a stranger could use your name in a report without knowing it
- AE-00781 - Fixed bug where portraits could show beards through masks
- AE-00782 - Fixed bug where blinking could draw eyelids over sunglasses
- AE-00089 - Fixed bug where an officer could issue a warning without recording a witnessed offence when it escalated
- AE-00090 - Fixed bug where white shirt pixels could show through pinstripe jacket elbows
- AE-00091 - Fixed bug where a reserve officer could be directed back to their normal beat while responding to a search
- AE-00082 - Fixed bug where Police Officers could miss a nearby drawn weapon until their awareness update
- AE-00083 - Fixed bug where the General Store counter had no recognisable cash register model
- AE-00084 - Fixed bug where residents could repeatedly wait on the same blocked wander route
- AE-00085 - Fixed bug where a resident could remain stuck indefinitely trying to reach an inaccessible meal stop


### Blocks
- AE-00792 - Fixed bug where small register bundles could merge when loading a save

### Gameplay
- AE-00793 - Fixed bug where closing the phone could prevent the diner and General Store menus from opening
- AE-00794 - Fixed bug where expired Police warnings could remain on the HUD
- AE-00789 - Fixed bug where a quick tap of the cover key could be missed
- AE-00790 - Fixed bug where running into cover could pull you straight back out
- AE-00785 - Fixed bug where releasing aim and interacting together could select the previous person
- AE-00786 - Fixed bug where tapping aim again could leave the prompt blank
- AE-00787 - Fixed bug where the clock could cover identification clues as wanted stars appeared
- AE-00788 - Fixed bug where the minimap could cover dialogue choices
- AE-00079 - Fixed bug where a fugitive killed during an active pursuit could avoid recapture
- AE-00080 - Fixed bug where pursuit recapture skipped the guarded hospital recovery before returning to custody
- AE-00081 - Fixed bug where a free resident could be returned to jail by an expired hospital guard timer
- AE-00086 - Fixed bug where small cover corrections could become full steps
- AE-00087 - Fixed bug where cover could stay active after relocation
- AE-00092 - Fixed bug where beds could face away from their access points and upstairs sleepers could appear on the wrong floor
- AE-00088 - Fixed bug where a rejected transfer at the money limit could wrap the balance below zero

### Items
- AE-00783 - Fixed bug where changing outfits quickly could leave the previous clothes on screen
- AE-00784 - Fixed bug where T-shirts and polos appeared with long sleeves

# Alpha 0.0.0.6 - "TIME SERVED"

Mostly fixes this time. Do the crime, do the time, then walk out clean.

## Changes
### Gameplay
- Changed serving your sentence so your Wanted level and the Heat from those crimes now clear when you are released
- Changed the holster key so it now puts a melee weapon back in your inventory and leaves you with bare fists
- Changed drawing a gun so anything in your off hand now goes back into your inventory
- Changed gunshots so they now have a fuller boom and a longer tail
- Removed combat levels from the pause menu and from above people
### NPC's
- Changed Police Officers so they now only call you by name once they know who you are
- Changed store staff so they now refuse to serve anyone who robbed their till that day, or anyone holding a gun on them
- Changed guards so they now fight back when a prisoner attacks them

## Technical Changes
### Gameplay
- Changed the game version to Alpha 0.0.0.6

## Fixed Bugs
### Gameplay
- AE-00065 - Fixed bug where the police said they never put a name to it even after issuing a warrant
- AE-00067 - Fixed bug where Wanted level and Heat stayed after release from custody
- AE-00068 - Fixed bug where you could still buy food while robbing a store
- AE-00069 - Fixed bug where RPG combat levels still showed in the pause menu
- AE-00070 - Fixed bug where dying to anyone but the police while on the run sent you back to jail instead of the hospital
- AE-00072 - Fixed bug where melee weapons could not be put away
- AE-00073 - Fixed bug where a weapon in the off hand came back when you drew a gun and broke aiming
- AE-00074 - Fixed bug where your head kept turning with the camera while looking at your phone
- AE-00077 - Fixed bug where gunshots sounded thin and cut off
- AE-00078 - Fixed bug where some dialogue options did nothing when picked
### Blocks
- AE-00076 - Fixed bug where bullets passed through crates and boxes that fists could break
### NPC's
- AE-00066 - Fixed bug where the police shouted your name while searching for you even though nobody knew who you were
- AE-00071 - Fixed bug where guards didn't attack prisoners even in self defence
- AE-00075 - Fixed bug where NPC's slept standing up

# Alpha 0.0.0.5 - "FAMILY BUSINESS"

The Family finally has enough people to need a meeting room.

## New Features
### Gameplay
- Added a mask slot. Balaclavas and bandanas can now be worn, and witnesses can't describe a masked face
- Added dropping guns from the weapon wheel. Hover a gun and press G to drop it, drawing it first if it is holstered
- Added map markers for guns you drop. A dropped gun you own is now shown on the radar until you collect it from a gun locker
- Added a proper death. You now ragdoll, the moment freezes into black and white, and "DEAD" fills the screen before you respawn
- Added identifiers under the wanted stars. The police now only know what they have seen: your face, clothes, mask, eyewear, accomplices and camera footage
- Added real escapes. Breaking out of jail or the State Prison now makes you a fugitive instead of putting you back in your cell
- Added developer commands for Wanted level, Heat, money, needs, jail, prison, release, escape and pardon
- Added the population command for developers, which shows who is in town and why arrivals were put off
### Blocks
- Added a private meeting room, an office and a storeroom to the Social Club
### Items
- Added the Balaclava and the Bandana to Clothing & Salon
- Added 15 hairstyles: Clipped Short, Combed Back, Combed Forward, Conservative Part, Corn Rows, Curly Short, Fade, Flat Top, Long and Straight, Long and Wavy, Medium Dreads, Messy, Pompadour, Ponytail and Small Afro
- Added 15 facial hair styles: 5 O'Clock Shadow, Balbo, Chevron, Chin Strap, Full Beard, Full Goatee, Handlebar Mustache, Hollywoodian, Horseshoe, Long Beard, Mutton Chops, Pencil Mustache, Short Goatee, Soul Patch and Trimmed Beard
### NPC's
- Added the Family's full roster. Don Vito now leads the Italian Mafia with an Underboss, two Capos, three Soldiers and three Associates
- Added locals, tourists and vagrants who now come and go around town so the streets are never empty
- Added visitors staying on. A visitor you get to know, or who sees a crime, now stays in town for good
- Added a five-member SWAT team at both the DevCity and DevTown Police Departments. The team nearest the trouble now responds, and both answer a statewide emergency
- Added walks for each kind of person. Police Officers walk upright, SWAT move low and ready, the Family swaggers, clerks are brisk and vagrants shuffle

## Changes
### Gameplay
- Changed the wanted stars so they now sit at the very top right corner
- Changed the equipped weapon and ammo count so they now sit at the bottom right corner, clear of KLASP prompts
- Changed looting so bodies, pockets, crates, shelves and cash drawers now each have their own look
- Changed the inventory so it is now always titled Inventory while you loot
- Changed gunshots so pistols, revolvers, shotguns and rifles now have real weight up close
- Changed KLASP so it now steps aside while any menu, loot window, phone or shop is open, and comes back when you close it
- Changed KLASP so its prompts now hide while you aim a gun
- Changed the death camera so it now circles your body from where your camera was
### Items
- Changed salon prices to cover every new hairstyle
- Changed old characters' hair and beards so they now carry over to the closest new style
### NPC's
- Changed handguns so they are now carried in one hand and aimed with two
- Changed reloading so every gun now has its own reload, whether it uses a magazine, a cylinder, shells, a bolt or a belt
- Changed the phone so it is now held up in front of the face and read
- Changed the Family's leaders so they now wear pinstripe suits
- Changed tired residents so they now walk with a heavier step

## Technical Changes
### Gameplay
- Changed shadows so the lamps that cast them now hold onto them instead of trading them as you move
- Changed crates so a battered crate now only collides with what is left of it
- Changed broken furniture so the parts that are knocked off no longer block the way
- Removed leftover quest and encounter code from the engine
- Removed animal, fish and horse commands from the developer console
- Changed the game version to Alpha 0.0.0.5
### NPC's
- Changed the Family's leader so nothing in the game now depends on his name

## Fixed Bugs
### Gameplay
- AE-00047 - Fixed bug where being killed by the police sent you to jail without dying first
- AE-00048 - Fixed bug where breaking out of jail or prison just put you back in your cell
- AE-00049 - Fixed bug where KLASP sometimes showed ammo instead of key glyphs
- AE-00050 - Fixed bug where KLASP glyphs broke while holding a gun
- AE-00051 - Fixed bug where KLASP prompts got in the way of the loot window
- AE-00052 - Fixed bug where pistols and shotguns sounded like pellet guns
- AE-00053 - Fixed bug where shadows flickered on the player and NPC's
- AE-00054 - Fixed bug where the death camera could swing over to a killer across the map
- AE-00055 - Fixed bug where a long container name ran into the close hint
- AE-00064 - Fixed bug where dying as a fugitive with no police chasing you sent you straight back to jail
### Blocks
- AE-00056 - Fixed bug where destroyed objects still had collision as if they were whole
### Items
- AE-00057 - Fixed bug where reload animations did not play
### NPC's
- AE-00058 - Fixed bug where Police Officers didn't run to alarms
- AE-00059 - Fixed bug where Police Officers didn't search properly for a wanted player
- AE-00060 - Fixed bug where Police Officers didn't set up a perimeter
- AE-00061 - Fixed bug where SWAT didn't clear buildings room by room
- AE-00062 - Fixed bug where characters held their phone against their chest
- AE-00063 - Fixed bug where witnesses could never confirm who an unmasked offender was

# Alpha 0.0.0.4 - "HANDS WHERE I CAN SEE THEM"

The police finally noticed you were holding a gun.

## New Features
### Gameplay
- Added KLASP, the new way to interact with everything. Hold aim on a resident to Greet, Talk, Antagonize, Provoke or Defuse
- Added pickup glyphs. Small items within reach now show the key to pick them up
- Added security systems to ten buildings. Cameras now record crimes, alarms now call the police, and both can be switched off at the panel
- Added the footage computer, where you can now review and erase tapes before the police collect them
- Added contextual cover against any wall or block one or two high. Lean out, shoot over the top or fire blind
- Added melee soft lock. Swinging at someone close in front of you now squares you up to them
- Added a counter screen at the diner and the General Store with the full menu, prices and stock
- Added the Union. Anyone with a job can now join through the steward at the Union Hall and climb from Union Member to Union President
- Added the Union wage. Active Union members now earn 5% more on every legitimate paycheck, paid by the employer, with no dues
- Added helpers for Union officers. A Business Agent and up can now take on a fellow member to follow them or keep watch
- Added the Family's card table at the Social Club, where Mafia members can now set the Family's local priority and give orders to their helper
- Added the Union notice board and reception desk, where members can now check the treasury and their own standing
- Added keycaps to every key prompt. Prompts, pickups and menus now show a drawn key instead of plain text
- Added Union representation. A Shop Steward and up can now press an employer to pay a member's unpaid wages
- Added Union assistance. The Union President can now help a member owed wages out of the Union treasury
- Added work stoppages. The Union President can now call a stoppage at a business that owes members wages, and only willing members walk out
- Added income tax. Legitimate paychecks now have 6% withheld
- Added sales tax. Shop purchases now cost 3% more, paid to the government
- Added wage receipts to Finances, which now show your pay, the Union rate, the tax taken and anything still owed
- Added the department budget to the police duty screen
### Blocks
- Added the Union Hall in DevTown, with a reception desk, meeting tables and the President's office
### Items
- Added the knife, nightstick, pool cue, bat and axe as melee weapons, each with its own swing and timing
- Added proper models for burgers, diner meals, sandwiches, soda, coffee, chips, bandages, bouquets and pet food
- Added the tactical kit: tactical shirt, cargo trousers, boots, helmet and ballistic vest
- Added the DevTown Police uniform and cap
- Added the pinstripe suit, sold at Clothing & Salon as a dress shirt, jacket, trousers and oxfords
- Added jackets and vests, which are now worn over your top
### NPC's
- Added warnings from Police Officers. Officers now tell you to put a drawn weapon away, give a last warning, then give you a star
- Added batons and pistols for every Police Officer, a pump shotgun for the sergeant and carbines for the tactical team
- Added Union membership for Priya Shah and Lou Martin, who now earn the Union wage at their shifts
- Added picketing. Members on a stoppage now stand outside the door instead of working

## Changes
### Gameplay
- Changed body armour so it is now the ballistic vest you wear, which wears down and can be shot through
- Changed pointing a gun at an Officer so it is now an instant star, and they now shoot back
- Changed Officers so they now only draw a gun when you have one out
- Changed Officers so they now hold you at gunpoint instead of writing you a ticket while your gun is out
- Changed holstering so it now leaves you with your fists, as does picking an empty weapon slot
- Changed reloading so it now only happens with the gun out
- Changed gore so a point-blank shotgun blast or explosion now destroys a limb entirely instead of knocking it off
- Changed the phone so the world now keeps moving while it is open
- Changed the phones' home screens with new wallpapers for each make
- Changed the Gunstore and Clothing & Salon screens to a cleaner, sharper layout
- Changed the inventory to a solid panel that is now easier to read
- Changed police zones on the radar so the streets now show through them
- Changed the menu, map, pickup and wanted sounds to new recordings
- Changed reload sounds so they now match each gun's action
- Removed the Quick Wheel
- Changed the factions to three organisations: Law Enforcement, the Union and the Italian Mafia
- Changed the top Law Enforcement rank so it is now Chief of Police
- Changed memberships so the Union and the Mafia can now be held together, but never with an executive post in both
- Changed Law Enforcement so it now can't be joined alongside the Union, the Mafia or contract work
- Changed Mafia jobs so they now pay $100-250 in cash from the Family's treasury
- Changed job offers so unpaid duties now say they are unpaid
- Changed street deals at the basketball court so they now need someone to vouch for you or contract work
- Removed the street gang and the Yakuza
- Changed shop prices so the tax and whether Pocket Cash or Checking pays now show before you buy
- Changed purchases so a total of $1,000 or more with tax now comes out of Checking
- Changed unpaid wages so they are now owed to you until the employer can pay
- Changed fines and arrest fees so they now go to the government
- Changed police funding so the department is now paid from taxes and fines
- Removed the $60 arrest bonus for Police Officers
- Changed the storefront's hire offer so it now shows what a Union member costs
### Blocks
- Changed the import office so it is now the Union Hall
- Changed the garage by the basketball court so it is now the Social Club, the Mafia's headquarters
### Items
- Changed the target so it is now called the Shooting target, the sconce the Wall light and the weapon rack the Gun rack
### NPC's
- Changed residents so they now move between tasks at work and around town instead of standing still
- Changed residents so they now stop and face you when you greet them
- Changed residents so they now shout for the police instead of the guards
- Changed shop staff so they now eat at their own counter during a shift
- Changed Kenji Arai and Mika Sato so they now run the Union as its President and Shop Steward
- Changed Vincent Moretti so the Family is now run from the Social Club
- Changed Dee Brooks and Tasha Reed so they now work the basketball court for themselves
- Changed anyone keeping an eye on you so they now put off their lunch until they are done
- Changed residents so they now only buy a meal they can pay for with the tax

## Technical Changes
### Gameplay
- Changed old saves so the Union is now founded with its members when they load
- Changed old saves so the government treasury now opens and unpaid wages carry over when they load
- Removed leftover fantasy code, creature sounds and monster data from the engine
- Removed medieval furniture from the engine, including thrones, tapestries, candelabras and spinning wheels
### NPC's
- Changed shut doors so nobody can now see through them
- Changed short walks inside buildings so residents now plan their way around walls

## Fixed Bugs
### Gameplay
- AE-00019 - Fixed bug where opening the phone paused the game
- AE-00020 - Fixed bug where guns could be reloaded while holstered
- AE-00021 - Fixed bug where holstering a gun did not leave you with your fists
- AE-00022 - Fixed bug where objects could be used through glass
- AE-00023 - Fixed bug where you could not shoot from cover or around corners
- AE-00024 - Fixed bug where shots over low cover missed the person in your crosshair
- AE-00025 - Fixed bug where melee swings at someone right in front of you could miss
- AE-00026 - Fixed bug where the Gunstore description ran under your cash
- AE-00044 - Fixed bug where Escape, Backspace, Delete, Insert, Home, End and keypad Enter showed as "Key" and a number in prompts and settings
- AE-00045 - Fixed bug where a point-blank shotgun blast to the head sometimes left the head in place
- AE-00046 - Fixed bug where accented names like "Maître d'" showed a question mark
### Blocks
- AE-00027 - Fixed bug where the door at 243 4 330 was sideways
- AE-00028 - Fixed bug where the building at 187 4 191 had bad reflections
- AE-00029 - Fixed bug where the leaves at 239 4 239 had no collision
- AE-00030 - Fixed bug where breaking store shelves dropped oversized pieces
- AE-00031 - Fixed bug where security cameras, computers and alarm panels disappeared after loading a save
### NPC's
- AE-00032 - Fixed bug where NPC's stood around doing nothing
- AE-00033 - Fixed bug where NPC's could see through closed doors
- AE-00034 - Fixed bug where Police Officers ignored drawn weapons
- AE-00035 - Fixed bug where the patrol Officer could not leave the police station
- AE-00036 - Fixed bug where Police staff got stuck at the sergeant's office door
- AE-00037 - Fixed bug where residents walked into walls inside buildings
- AE-00038 - Fixed bug where a resident walked off as soon as you greeted them
- AE-00039 - Fixed bug where a DevTown Officer never reported crimes seen in DevCity
- AE-00040 - Fixed bug where a new crime was added to a case that was already closed
- AE-00041 - Fixed bug where Police Officers walked off for lunch in the middle of a warning
- AE-00042 - Fixed bug where the diner was left unstaffed while its cook went to the General Store for lunch
- AE-00043 - Fixed bug where Police Officers searched the same crime scene over and over

# Alpha 0.0.0.3 - "TAKE COVER, TAKE CALLS"

Your phone finally rings, your shotgun finally hits, and the jail doors finally open.

## New Features
### Gameplay
- Added three phones: the Pane Phone, the Kore ePhone and the Aurora Phone, each with its own look, home screen and settings
- Added six phone apps: Contacts, Messages, Map, Town, Camera and Settings
- Added calls. Contacts can now ring you, and you can call anyone you know
- Added messages. Job offers, promotions and overdue rent now arrive as texts
- Added the phone camera, which now keeps up to ten photos on each phone and has a selfie mode
- Added the phone in your hand. Your character now holds the phone up while using it
- Added waypoints you can now set from the Map app
- Added a daily jail and prison routine. Cell doors now open in the morning and lock at lights-out
- Added locked staff doors that now only open for the people who work there
- Added the option to take a uniform off a downed Officer
### Items
- Added the Pane Phone, Kore ePhone and Aurora Phone, sold at the General Store
- Added the Police duty shirt, Police cap and Police boots
- Added the inmate jumpsuit, trousers and slippers, issued at booking
### NPC's
- Added full uniforms for Police Officers and medics

## Changes
### Gameplay
- Changed the phone key to the Up Arrow. The arrow keys, Enter and Backspace now drive the phone
- Changed cover to Left Alt. Tapping it now runs you to the nearest cover automatically
- Changed combat damage to be realistic. Headshots now kill, and arms and legs now take less damage than the chest
- Changed shotguns so they now tear off heads and limbs up close
- Changed body armour so it now protects the chest only and wears down as it takes hits
- Changed new guns so they now go straight to your weapon wheel. A full slot now drops your old gun on the ground
- Changed picked-up clothes so they now go to your pack until you put them away in a wardrobe
- Changed the clothes counter so nothing is tried on until you pick it
- Changed the HUD so the fist and every gun icon are now the same size
- Changed Checking so it now shows in blue under your cash whenever it changes
- Changed the wanted stars so they are now bigger and easier to see, with no text underneath
- Changed police zones on the map so they now tint the whole area
- Changed notifications so they now wrap onto two lines instead of being cut off
- Changed the jail and prison panel to one short line
- Changed loading screen tips so they are now larger and easier to read
- Changed the inventory to a cleaner grid with colour-coded items
- Changed the world so it now keeps moving while you use the phone camera or talk on a call
- Changed deleting a photo so it now asks you to confirm first
- Changed injuries so a hurt leg now slows your sprint, a hurt arm now shakes your aim and slows reloads, and a hurt chest now slows your breathing
- Changed conversations so there are fewer repeated and dead-end options
- Changed the landlord so renting a room is now one option
- Removed inventory sorting
- Removed the police alert box under the wanted stars
- Removed damage numbers

## Technical Changes
- Changed every gunshot to new recordings with more weight and a natural echo
- Added crash reports that now include the last things you did before the crash
- Changed old saves so they now load even when part of them comes from an older version

## Fixed Bugs
### Gameplay
- AE-00006 - Fixed bug where you could not break out of jail or prison
- AE-00007 - Fixed bug where cell doors stayed locked so you could never leave your cell
- AE-00008 - Fixed bug where pressing F10 crashed the game
- AE-00009 - Fixed bug where shooting from cover hit the cover instead of the target
- AE-00010 - Fixed bug where some older saves would not load
### Items
- AE-00011 - Fixed bug where shotguns did no damage
- AE-00012 - Fixed bug where bought guns went into your pack instead of your weapon wheel
### Blocks
- AE-00013 - Fixed bug where fake doors in DevCity were invisible walls
- AE-00014 - Fixed bug where the restaurant and import office back doors could not be used by anyone
### NPC's
- AE-00015 - Fixed bug where Police Officers wore plain clothes instead of their uniform
- AE-00016 - Fixed bug where staff could get stuck at their own locked doors

# Alpha 0.0.0.2 - "STREET SMARTS"

No more levelling up, just a lot more city to get in trouble in.

## New Features
### Gameplay
- Added a new character creator where skin, build, face, eyes and hair are all free the first time
- Added DevTown, a quieter suburb east of DevCity with its own Police Department, Officers and districts
- Added a radar minimap and a full map with icons for shops, police stations and your property
- Added a cover system. Press C to take cover, peek out to shoot or fire blind
- Added Focus, which slows time for a few seconds once unlocked at the Gunstore range
- Added the Gunstore range, where ten hits in a minute earns your first Focus
- Players can now join the Yakuza through the import office
- Players can now hold a job and a faction membership at the same time, as long as the two get along
- Added five ranks for every faction, each promotion earned with a milestone mission
- Added a six-star wanted level. Police now recognise you by your face, clothes, weapon, the company you keep and camera footage
- Added police perimeters on the radar while Officers search or investigate an area
- Added the State Prison for serious crimes, with a workshop that takes time off your sentence
- Added an escape route from the State Prison for anyone who puts in a shift at the workshop
- Police Officers can now check open investigations from the Duty menu
### Items
- Added 27 guns across nine types, each with its real name and price
- Added suppressors, scopes, red dots, lasers, a stat upgrade, colours and camo at the Gunstore
- Added the Knife, Baseball Bat, Pool Cue, Axe, Baton, Grenade and Sticky Bomb
### Blocks
- Added breakable wooden cover that splinters under gunfire and explosions
### NPC's
- Added Kenji Arai and Mika Sato at the import office
- Added tactical and reserve Police Officers who show up at higher wanted levels
- Added Prison Guards and an Intake Officer at the State Prison

## Changes
- Changed the whole interface to a cleaner, modern city look with new fonts
- Changed the title screen to a simple black menu
- Changed the HUD so the clock, health, cash, Checking and weapon now sit together in the top right
- Changed the character preview so it now only turns when you drag it
- Changed V to now switch shoulders
- Changed the clothes shop and your wardrobe to share one screen where you can try anything on for free
- Changed the starting money to $100 Pocket Cash and $0 Checking
- Changed the default Crouch key to Left Control, including for anyone with older saved settings
- Changed gun models so scopes, magazines and bipods are now clearer
- Changed the KSG-12 so it now shows its twin magazine tubes, and the Raijin 12 so it now takes a box magazine
- Changed parkour so every vault, climb, hang and shoulder charge is now available from the start
- Changed maximum stamina, which has increased slightly
- Changed pickpocketing to now use the same odds for everyone
- Changed dying in a police chase so it now lands you back in custody
- Changed the County Jail bunk so you can now sleep until release
- Changed the Police so they now carry Batons
- Removed skills, experience and levelling up, along with the level-up light show
- Removed all music
- Removed first-person view
- Removed the chat box, plus the Character, Skills and Journal tabs
- Removed player-founded groups for now

## Technical Changes
- Added real recorded sounds for every gun, reload and explosion
- The world now pauses behind full-screen menus

## Fixed Bugs
### Gameplay
- AE-00004 - Fixed bug where the mouse cursor disappeared while typing your name
- AE-00005 - Fixed bug where the character creator only let you enter a name

# Alpha 0.0.0.1 - "GENESIS"

Let there be... a DarkProject.

## New Features
### Gameplay
- Ported assets from ProjectRPG to create DarkProject
- Added DevCity, a city surrounded by wilderness, with stores, apartments, a police station, a hospital and more
- Players can now rent an apartment, pay rent, furnish it and set it as a safehouse
- Players can now take jobs at the store, clinic or police station, or with the street crew, the Family or the alley contact
- Added Pocket Cash, Checking and Savings, usable at any ATM
- Added a phone with contacts, opportunities, finances, character and duty pages
- Character creation is now just your first name, last name and nickname. Everyone starts in their underwear, and your look is up to you once you're in town
- Police now respond with up to three stars. Hollow stars mean they're searching; filled stars mean they've spotted you. Lose them and the search eventually goes quiet, but your warrant doesn't
- Westside and Eastside now each have their own Heat, which cools off over time
- Your phone now has a Legal page with your warrants, fines (payable from Checking), case history and where the police are looking
- Big incidents now make the DevCity News, and the Gunstore closes for a couple of hours
- Some residents now deal in Packages A, B and C. Find them, get introduced, and trade at prices that change daily, but the police take an interest if anyone sees
- Your safehouse locker can now hold up to 40 packages, and a jacket with a hidden lining lets you carry 20 instead of 12
- Your phone now has a Market page with your contacts, the prices you've seen, market news and your profits
- Hold TAB to open the weapon selector: pick one of your four gun slots, or let go in the middle to keep what you have
- Pistols and Rifles get SFX
- Rifles you carry now hang slung across your back where everyone can see them
### Items
- Added the Pistol and Rifle, plus ammunition and a Stash Bag
- Added sandwiches, burgers, coffee, soda, chips, bandages, flowers and trauma kits
- Added 23 garments and accessories, haircuts, hair dyes and tattoos
### NPC's
- Added 20 residents with jobs, homes and daily routines, all wearing real clothes, with uniforms for the police and medics
- Residents now remember what they saw and can report it to the police

## Changes
- The days of the week are now Sunday through Saturday
- Lockers now show their own name instead of an old bank's
- Joining the police now hands you a uniform, which goes back when you leave
- Death now costs your Pocket Cash and a hospital fee, and you wake at the hospital or your safehouse
- Getting arrested now means time in a jail cell that only counts down while you play

## Technical Changes
- The engine now lights the lamps nearest to you first in busy streets
- The game window no longer shows the placeholder icon for now
- The Updates panel on the title screen now shows these patch notes

## Fixed Bugs
- AE-00001 - Fixed bug where nearby lamps could stay dark while distant ones were lit
### Items
- AE-00002 - Fixed bug where drawing a gun shuffled your weapon slots, so pressing the same number twice pulled out a different gun
### NPC's
- AE-00003 - Fixed bug where people with nothing on were still drawn fully dressed
