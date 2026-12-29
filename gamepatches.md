# Alpha 0.0.2.5 - Nothing to Declare

Astratto North: Hoodie, Simon Nasir, Chris Hyde and David Morales
Astratto South: Shadow, Aaron Rogers, Leslie Mills and Andrew Horton

You wash up in your underwear and somebody else already owns the block.

## New Features

### Blocks
- Added citrus groves along Orchard Highway, with grass, shells and basalt now visible underfoot
- Added four empty buildings that crews can now move into, with boards on the windows until somebody does
- Added ohia lehua, taro and hibiscus to PARADISO

### NPCs
- Added five faces for men and five for women that players can now choose from in the character creator
- Added crews that now take over buildings by themselves, and take them from each other
- Added protection money. Crews can now ask businesses for a share, including yours, and refusing may cost you a window

### Gameplay
- Added an intro cinematic, "Nothing to Declare", that now follows you off the ferry and into the square in one take. Space, Enter or Esc skips it

## Changes

### Blocks
- Changed the summit camera so it now frames the ridge with Lake Eden behind it
- Changed the PARADISO survey so it now shows the expanded city limits, Jefferson, Lake Eden and the Esmerelda and Delgado rivers
- Changed the banks of the island's five natural waterways so they now vary in height, with gravel bars in the water
- Changed the four mountain springs so the water now emerges between basalt rocks
- Changed distant koa and pine trees so their crowns now hold their shape

### Items
- Changed gun sounds so ten guns now have better recordings, shots ring out longer and suppressors now really quiet them
- Changed deals so goods and money now pass from hand to hand
- Changed clothing so lettering now follows the chest, and collars, cuffs and jackets no longer overlap

### Gameplay
- Changed the wanted level so one witness is no longer enough, and one or two stars now end at the county line
- Changed windward hills so they now catch more morning showers, with clouds building inland in the afternoon
- Changed raindrops so gusts now push them into short splashes on soil and spreading rings on water
- Changed rain so it now follows the clouds across the map and falls in fine and heavy drops

## Technical Changes

### Gameplay
- Added AstrattoSkript, our own language for missions and cinematics, with its compiler KMPYLR and SERVELLO, the part of the engine that now runs them
- Added a Cinematic mode to AstrattoCam that now picks the lens, spot and camera move for scenes
- Added a Director mode to AstrattoCam, now in the pause menu. Players can build a set, cast it, walk people through a scene and cut it into a film
- Changed the developer console so it now runs inside the Astratto Engine
- Changed the name of the engine's sound to UltraAudio, with new reverb, reflections and distance that now make places sound their size
- Changed AstrattoCam so full-body shots now lose marks when feet slip past the side of the frame
- Changed EXSTRESS so a sustained stretch of poor footage can now fail a take even when its average passes
- Changed EXSTRESS so it now grades films out of 10, rejects anything under 5 and films fights, shootings and close-ups at 30 pictures a second

## Fixed Bugs

### Blocks
- AE-01134 - Fixed bug where a strip of dry land cut rivers off from the lake or sea
- AE-01138 - Fixed bug where boards stayed on the windows after a crew moved in

### Items
- AE-01135 - Fixed bug where heels had sneaker stripes and the front of bare feet was missing

### Gameplay
- AE-01139 - Fixed bug where sounds at the edge of the map echoed like they were indoors
- AE-01136 - Fixed bug where jumping during a downhill sprint sometimes failed
- AE-01137 - Fixed bug where a second flash of lightning jumped across the island or disappeared

# Alpha 0.0.2.4 - Come Hell or High Water

Astratto North: Hoodie, Simon Nasir, Chris Hyde and David Morales
Astratto South: Shadow, Aaron Rogers, Leslie Mills and Andrew Horton

The neighbors now have your back, or your wallet.

## Team News
- Simon Nasir, Chris Hyde and David Morales have joined Astratto North. Jim Greene, Adam White and Alex Brown have left

## New Features

### Blocks
- Added storage boxes to every home. Players can now store items in theirs, and pick, rob or smash the others
- Added palms, pines and woodland to PARADISO, with ground cover that now changes from beach to hillside
- Added silver thatch, beach sunflowers and heliconia that now grow in different parts of the island

### Items
- Added a backpack and a duffel bag that players can now wear and open in the inventory. The gunstore now sells the backpack

### NPCs
- Added companions. Residents who like you can now come along, some of them for pay, and wait, follow, help in a fight or leave for reasons of their own
- Added arguments between residents that can now turn into fights, with friends stepping in and bystanders helping the hurt
- Added burglaries. Residents short on money can now break into homes, and owners can catch them
- Added muggings between residents. Victims can now pay, refuse or offer help, and bystanders can step in
- Added lost cash that residents can now find and keep or give back

### Gameplay
- Added a new inventory that now shows your character, weapons, bags and money on one screen
- Added a fight camera that now moves to the side so you can see your punches land
- Added limps after leg wounds that now fade as the leg heals
- Added a river camera that now looks along Emerald River

## Changes

### Blocks
- Changed the island's five natural waterways so they now curve between surveyed points
- Changed river currents so ripples now turn with the bends
- Changed plants so palms, pines, trailing vines and sea oats now each move differently in the wind

### Items
- Changed clothing and shoes so seams, cuffs and soles now follow the shape of the wearer and catch the light as you move
- Changed trouser cuffs so sandals, socks and heels now show when you stand or crouch
- Changed food so it now stacks up to five, ammo boxes up to 60 and explosives up to two

### NPCs
- Changed residents so their temperament now shows in how they fight
- Changed muggings so a resident who really needs the money now comes up to you, and you can now offer help instead

### Gameplay
- Changed hand-to-hand combat. Punches, blocks, dodges, shoves and falls now have new animations and reactions
- Changed conversations so a small card now shows who you are talking to and their mood
- Changed the inventory so the world now keeps moving while it is open, and getting hit now closes it
- Changed dispatch messages so they now only cover your own crimes and disappear sooner
- Changed storms so squalls now have a darker leading edge and ridges now stay visible longer after a flash
- Changed the survey map so it now shows the current map revision and a scale measured at sea level
- Removed the yellow marker over objects you can use

## Technical Changes

### Gameplay
- Changed film reviews so they now rate framing and the recorded picture on a five-point scale and finish faster
- Changed the survey camera so it now checks for trunks and inland water when picking a view

## Fixed Bugs

### Blocks
- AE-01116 - Fixed bug where opening one gunstore locker opened all three

### Items
- AE-01131 - Fixed bug where white T-shirts had a blue stripe across the waist
- AE-01132 - Fixed bug where ball jerseys flared out over the hips
- AE-01133 - Fixed bug where skirts did not follow the thighs when seated

### NPCs
- AE-01112 - Fixed bug where residents read out their own description when you talked to them
- AE-01113 - Fixed bug where some replies, such as Compliment, got no answer
- AE-01114 - Fixed bug where gang members called for the police
- AE-01115 - Fixed bug where ponytails floated behind the head
- AE-01118 - Fixed bug where witnesses froze when an Officer stood behind a wall
- AE-01119 - Fixed bug where Officers were charged with assault for subduing someone resisting arrest
- AE-01120 - Fixed bug where Officers clubbed or shot people just for having a bounty
- AE-01121 - Fixed bug where people were charged with a crime for defending themselves
- AE-01125 - Fixed bug where residents stayed frozen after being moved out of a seat
- AE-01126 - Fixed bug where a helper following you ignored a fire next to them

### Gameplay
- AE-01117 - Fixed bug where dispatch messages stayed on screen after death or booking
- AE-01122 - Fixed bug where punches at someone on the ground never reached
- AE-01123 - Fixed bug where elbows and wrists snapped during punches
- AE-01124 - Fixed bug where shots at the hip counted as hits to the torso
- AE-01127 - Fixed bug where you could swim past the visible bank at river bends
- AE-01128 - Fixed bug where walking speed drifted as you moved away from the middle of the map
- AE-01129 - Fixed bug where you landed inside a tree after switching off flight in PARADISO
- AE-01130 - Fixed bug where a dark line crossed the horizon during lightning flashes over the mountain

# Alpha 0.0.2.3

Developer: Hoodie

## Team News
- Jim Greene, Adam White and Alex Brown have joined Astratto North
- Jim Greene is working on smart objects and how people react to crimes
- Adam White is working on ragdolls and gore
- Alex Brown is working on daily life and the economy
- Astratto South is Shadow (Mark Leonard), Aaron Rogers, Leslie Mills and Andrew Horton

## Clothing
- The clothing store now sells 176 garments instead of 54 (Leslie Mills, Hoodie)
- Added dresses, skirts, blazers, biker and denim jackets, sandals, heels, sun hats, bucket hats, visors and a hockey mask (Leslie Mills, Hoodie)
- Added patterns such as camo, leopard, tiger, gingham and hula (Leslie Mills, Hoodie)
- You can now wear socks, earrings, bracelets, body chains and watches (Leslie Mills, Hoodie)
- Dresses can't be worn over trousers. The store tells you what to take off first (Hoodie)

## Smart Objects
- Food from a vending machine now drops, and you bend down, take it and eat it (Jim Greene)
- Machines show "In use" while a resident is using them. You can still rob them (Jim Greene)
- You let go of what you're using when you get hit (Jim Greene)
- AE-01098: Fixed your arm dropping at once when lifting weights (Jim Greene)
- You can now sit down on a bench next to other people (Jim Greene)
- You and residents can now watch TV and use the stove and the fridge in rented apartments (Jim Greene)
- You can now throw things in the trash, and residents take out their garbage (Jim Greene)
- The restaurant's bar now serves coffee (Jim Greene)
- AE-01110: Fixed the fridge refusing fish you've cooked (Jim Greene)

## Police
- AE-01099: Fixed police knocking on a door that's already open. They shout through it and go in (Hoodie)
- AE-01100: Fixed officers running past a wounded colleague or being sent off to arrest somebody instead (Hoodie)
- Whoever can reach a wounded officer fastest on foot now goes to help (Hoodie)
- Officers now drag a wounded colleague out of a doorway and stay with them (Hoodie)
- Officers now arrest somebody they see smashing up a shop (Hoodie)
- Officers who only hear it now turn around and question whoever is standing in the wreckage (Hoodie)

## Residents
- Residents now eat at mealtimes, each at their own time (Alex Brown)
- Shops now keep the hours on their sign, though somebody working alone may still step out for dinner (Alex Brown)
- People near a stabbing now react in their own way, get to safety and call the police from there (Jim Greene)
- Scared people now find a way out that doesn't lead past whoever they're running from (Jim Greene)
- AE-01101: Fixed residents never calling the police about a body they found (Jim Greene)
- AE-01102: Fixed residents walking around buildings instead of through the next room (Hoodie)
- AE-01103: Fixed residents getting hungry more than twice as fast as they should (Alex Brown)
- AE-01104: Fixed the town's shops having almost no food after loading an old save (Alex Brown)
- AE-01106: Fixed the restaurant saying "Nobody serving" with a waiter standing there (Alex Brown)
- AE-01107: Fixed the store and the diner running out of food in the first days of a new game (Alex Brown)
- AE-01108: Fixed the army base's gate standing empty at night and in the afternoon. Guards now take turns (Alex Brown)
- AE-01109: Fixed soldiers standing inside each other at dinner. They now sit down in a mess hall (Alex Brown)

## Physics
- AE-01105: Fixed dead bodies sometimes jerking or flying apart (Adam White)

## Gore
- Bullets now leave entry and exit wounds, and blood soaks into clothes, runs down and dries (Adam White)
- Lost arms and legs now show torn cloth, muscle and bone (Adam White)
- People who lose an arm or get stabbed now react to it (Adam White)
- AE-01111: Fixed squinting faces showing two slits for each eye (Adam White)

## Weather
- Added new clouds, fog and rain to DevCity (Andrew Horton, Hoodie)

## PARADISO
- Rebuilt the island's terrain, coast and city areas (Aaron Rogers)
- Added regional weather with clouds, fog, rain, storms and rainbows (Andrew Horton)
- PARADISO is still in development and can't be reached in the main game (Shadow)

## Behind the Scenes
- Measured how people fall when they're shot, to make it look more human in a later update (Adam White)
- 2 of 82 smart objects are finished, and 57 more work partly. They come first in the next update (Jim Greene)
- Simulated three months of town life to find out who goes hungry and where the money goes (Alex Brown)

# Alpha 0.0.2.2

Developer: Hoodie

Somebody's selling on the corner, and somebody else is watching them do it.

## Team News
- Jon Smith, Howard Jenkins and Todd Williams have been hired onto the team at Astratto North
- Jon Smith is working on ragdolls, blood and gore
- Howard Jenkins is working on daily life and the economy
- Todd Williams is working on police raids and gang houses

## New Features

### NPCs
- Added a Kinfolk dealer who works the corner outside their compound. He offers drugs to people walking by and goes back inside when he runs low
- Residents now buy, turn him down or tell the police, depending on their temperament
- Added five Kinfolk members. Eight now work inside the compound and one works the corner

### Gameplay
- Added drug investigations. A tip now sends an Officer to watch the corner, and what they see can lead to a warrant and a raid

## Changes

### Gameplay
- Sleeping and serving time now play out hour by hour for the whole town, so people work, eat, sleep and get paid while you're gone
- Residents now buy the food they eat at home from the General Store
- Gangs now pay for their own supplies
- A full day now lasts 96 real minutes instead of 30, and every hour is the same length
- The restaurant now serves eight dishes and can run out
- Shops now order food every night and get it delivered the next day
- The diner now opens at 7 AM and the restaurant in the late morning, and the diner, restaurant and General Store are staffed into the evening
- The diner, restaurant and General Store now show their opening hours above the door
- Fifty more residents now pay for their own food
- Residents now shop for groceries on their way home from work
- Added eight new residents who work the new shifts
- Sandwiches and coffee now cost $5 everywhere

### NPCs
- NPCs now keep to the sidewalk instead of walking down the middle of the road
- NPCs shot in the leg can now give up, drop their gun and be cuffed while they're on the ground
- SWAT now lines up on both sides of the door, and one of them steps out and hammers on it before a raid
- SWAT now storms the room with gun lights on and spreads into the corners
- SWAT now keeps moving into the room while shooting instead of stopping in the doorway
- Officers can now grab an armed suspect who's within reach, make them drop the gun and take them down
- Officers now hold their fire when another Officer is behind the target
- Officers now call it out when another Officer is hit, and one of them goes over and stays
- Officers now collect guns from the floor after a raid and bag them as evidence
- Arrested NPCs now wait on their knees for another Officer if theirs gets called away
- Officers now search arrested suspects and lead them out one at a time once the building is clear
- Officers now give a suspect with a lowered gun time to drop it before shooting
- Officers now treat a suspect's gunshot wound before searching them
- NPCs on long shifts now eat at their post, and drop their food when the police knock
- NPCs no longer stop and stand in shop doorways
- Residents, soldiers and ambulance crew who are out of sight now keep eating, sleeping and working
- NPCs now heal while you sleep
- Gang members now check their guns, move around and warn each other while the police are at the door
- NPCs who decide to fight the police now shoot back
- NPCs now walk up to a seat, turn around and sit down properly
- NPCs no longer slow down at every corner

## Performance
- Much smoother frame rate, most of all in gunfights
- Removed most of the short freezes that happened while NPCs planned long walks or spoke for the first time

## Technical Changes

### Gameplay
- Removed old code the game no longer used

## Fixed Bugs

### NPCs
- AE-01084 - Fixed bug where a crime phoned in by a resident was ignored if the Officer who picked up worked in the other district
- AE-01085 - Fixed bug where NPCs held on the ground by an injury stopped reacting to everything around them
- AE-01086 - Fixed bug where SWAT stood inside the wall while waiting at a door
- AE-01087 - Fixed bug where NPCs who got stuck jumped to a new spot right in front of you
- AE-01088 - Fixed bug where NPCs on a stool stood up and sat down again over and over
- AE-01089 - Fixed bug where NPCs held food against their cheek instead of their mouth
- AE-01090 - Fixed bug where a door SWAT had just opened swung shut in front of them
- AE-01091 - Fixed bug where the back door of the gang clubhouse was blocked by two chairs
- AE-01092 - Fixed bug where an Officer was charged with assault for taking down a suspect during a raid
- AE-01093 - Fixed bug where gang members commented on blood as if they were passing by while in a gunfight or after giving up
- AE-01094 - Fixed bug where residents added in an update had no wallet, bank account or job in older saves
- AE-01095 - Fixed bug where an arrested NPC vanished and appeared in a cell when the Officer holding them was called away
- AE-01096 - Fixed bug where an Officer outside a raid was charged with assault for stopping a suspect who was running away
- AE-01097 - Fixed bug where Officers shot a suspect with a lowered gun a moment after shouting at them

# Alpha 0.0.2.1 - A Shore Thing

Developer: Shadow

## New Features

### World
- Added PARADISO’s coastline, Great Lake and six waterways to the new island map register

## Changes

### World
- Changed the island’s map labels to use the current names for all four counties and 16 districts

## Technical Changes

### World
- Added checks that now catch gaps between counties and misplaced river mouths

## Fixed Bugs

# Alpha 0.0.2.0 - Nerves of Steal

Developer: Hoodie

The town now has a temper, and the shops have a lot more worth taking.

## New Features

### NPCs
- Added 19 temperaments that decide how each resident meets trouble, from timid and avoidant to volatile and unyielding
- Residents who come across blood or a body now react in their own way. Some walk away, some stare, some go over to help, some get angry and some calmly call it in
- Residents now freeze with their hands up when a gun is pointed at them, and run once it's lowered
- Added a Dismiss action to let a resident go while they're at gunpoint
- Robbed residents may now break down crying before handing over their money, run off and call the police, or draw a gun of their own
- Added a crying pose and a phone-to-the-ear pose for calls
- Officers now walk their rounds at night with the weapon light on their gun instead of a torch
- Officers now walk over and secure guns they see lying on the ground
- Family crews now fight as a crew. They pin targets down while others go around the side
- Added four new kinds of squad. Bodyguards get their boss away and stand in front of the nearest gun, crews under attack at home hold the doors and windows, gangs lie in wait and open fire together, and Officers search in a spread line for someone who got away
- Squads now share out ten jobs: holding the front, going in first, flanking, pinning, long shots, cutting off escape, watching the rear, treating the wounded, calling out positions and guarding the boss
- Squad members now go to a downed partner and hold the wound until help comes
- Squad leaders now give hand signals to stop, move up and point out a target
- Gangs now fire at the last place they saw you to keep your head down. Officers only shoot at what they can see
- Fighters with a flank to take now call for covering fire and move while their squad keeps the other side's heads down
- People in a gunfight now call out what happens around them: a partner going down, the last suspect falling, getting back up after being hit, reaching a flank
- People now stop to watch arrests, injured people, police at work and fistfights. They shout at the fighters, and nobody hangs around once a weapon is out.
- Crowds keep their distance, some film on their phones, and they talk about what they see. Rain and late hours keep crowds small, and gunfire scatters them
- Added fear to residents. How close the gunfire is and how much nerve they have decide who runs, who looks round and who carries on
- Added personal space. Stand too close to a stranger and they shuffle away, then warn you, then leave. Hotheads you've already angered may swing instead
- Added spare-time choices. Bored residents head for something to do, lonely ones go where people are, and shaken ones go home and stay away from where it happened
- Added suspicion. Residents notice when you follow them, creep around in front of them or walk about with blood on you. They stare, then speak up or leave, then point you out to a nearby officer
- Officers now walk over when a resident points someone out, and tell them to move along
- Residents now remember who hurt or robbed them or their friends. They confront that person or keep away, and have something to say if they see them in handcuffs
- Residents now turn and comment the first time they see soldiers, SWAT, a police dog or an ambulance crew that day
- Added police dogs to searches for residents. If a dangerous suspect hides, a dog can track them down and hold them until officers arrive
- Added crowds at fires. People near the flames run or shout depending on their nerve, and others watch from a safe distance
- Added reactions to someone being on fire. Some people run, others yell at them to drop and roll
- Added new ways for residents to pass on news. What they say depends on whether they saw it, heard it from someone or found the body
- Residents who hid from gunfire now stay down until they've calmed down, and stay jumpy for a while after
- Added 5 idle animations for residents: stretching, checking the time, hands behind the neck, yawning and shading their eyes to look around. The hour, the weather, their nerves and trouble nearby decide which
- Added 5 group animations for conversations: laughing, pointing, clapping, arguing with their hands and leaning in to whisper
- Added two street gangs. The Kinfolk wear dark purple and Los Demonios wear yellow, each with their own names, looks, ranks and way of talking
- Added 20 facial expressions that players and residents now move between smoothly, from smug and embarrassed to terrified and dazed
- Residents who fear for their lives may now break a window and climb out of it. Glass cuts, and not everyone has the nerve
- Residents now open a conversation with what is going on around them, such as your injuries, blood on you, a nearby fire or the handcuffs they are wearing
- Gang members now react in their own way when they find one of their own dead
- Added detectives to murder cases. They examine the body, ask people nearby what they saw, and notice blood on clothes, matching shoes and fresh wounds before they name anyone
- Each kind of fighter now has its own habits for flanking, taking cover, covering fire and running away. Untrained shooters get worse as they're hurt
- Clerks held up at the register now open it and hand over the cash. Frightened ones cry and take longer
- Added SWAT breaches. The team now knocks, stacks up and takes the door with a ram, a shotgun or a charge
- Added 12 idle animations for Officers, from writing in a notebook to talking on the shoulder radio
- The Family, Los Demonios and the Kinfolk now each stand, walk, run and aim in their own way
- Added the Yakuza, with their own ranks, dark suits, stance, walk, idles and way of fighting. They speak clipped English mixed with Japanese slang
- Added gang compounds. Crews now run workshops, warehouses, bars and offices with real staff, goods and shifts, and defend them
- Added a Yakuza workshop, a Demonios warehouse and a Kinfolk bar to DevCity
- Added raids on compounds by Officers, SWAT and rival crews
- Players may now raid compounds alone. Crews warn a stranger twice before they fight, but a drawn gun or a hand in the stash gets no warning
- Added contracts. Residents and crews with a serious grievance may now pay to have someone killed, and players may take the work, pay for it or become the target
- Contract work is off until players turn it on in Opportunities. Contracts last three days, and the money is held until the job is done or returned if it isn't
- Players may now settle a contract against them by paying the person behind it
- Crews now notice missing goods and people on the floor, search the building and remember the face of anyone who came without a mask
- People inside a raided building now decide for themselves whether to fight, dump the goods, slip out, hide, call for help or give up
- SWAT teams may now hold their position, pull back when they take losses and send in replacements
- Officers now cut off runners, ask witnesses which way a suspect went and give them a chance to surrender

### Weapons
- Added 31 gun parts across 18 slots: barrels, frames, slides, handguards, grips, foregrips, stocks, iron sights, optics, lights, lasers, magazines, magwells, muzzles, triggers, bolts, shell saddles and tube extensions
- Each gun class now takes only the parts that suit it. Handguns get slides and magwells but never stocks or foregrips, shotguns get tubes and saddles but never optics, and snipers take very little
- Every fitted part now shows on the gun
- Added part bundles: a pistol light comes with the tactical frame it mounts on, and a rifle light or foregrip comes with a railed handguard
- Added the Model 580 farm pump shotgun look, with a walnut stock and ribbed pump, a long blued barrel and a brass bead
- Each gun now has its own way of being carried, held, aimed and fired, with its own kick
- Added new draws and holsters. Most people draw from the hip, gangs pull a pistol from their waistband and the Family reaches inside a jacket. Long guns swing round from the back
- Kinfolk now fire pistols one-handed and turned sideways, and the Family fires one-handed
- Shooters now stand with one foot forward, lean into the gun and take the kick through the shoulders
- Added a kneeling stance for anyone who stops to aim while crouched
- Pistol slides now snap back with each shot and lock open when empty. Pumps rack, bolts are thrown and lever guns are worked between shots
- Spent cases and shotgun hulls now fly from the ejection port in time with the action
- Glancing rounds off stone and steel now ricochet
- Every gun now has its own recorded gunshot
- Rounds now sound different hitting concrete, metal, wood, glass, dirt, soft things, flesh and water
- Rounds now leave chipped stone rings, torn wood, cracked glass and glowing marks on steel, and throw debris off whatever they hit
- Clothes now soak through and darken around a wound, and hard hits leave an exit wound
- Lost arms and legs now leave a torn sleeve or trouser leg behind, and blood jets from what is left
- Windows now crack on the first pistol round and shatter on the second, or on one heavy round
- Muzzle flashes now light up the surroundings and cast the shooter's shadow at night
- Added a compensator look for pistols, a bigger high-power scope for sniper rifles and longer magazine tubes for tube-fed guns

### Gunstore
- Rebuilt the Gunstore counter with Bundles, Sidearms, Longarms, Ammo & Equipment, Modify and Range tabs
- Added gun cards with Damage, Accuracy, Handling and Range bars out of 10 that flip over to show magazine size, loaded and spare ammo, fire style, brand and calibre
- Added Buy & Equip for guns and Buy Max for ammo
- Added Modify with Attachments and Cosmetics. Players can preview any part on the gun and see the predicted bars before buying
- Added four ready-made kits: Home Defence, Concealed Carry, Patrol Carbine and Hunter's Rifle
- Added animations for dropping, picking up, putting away and swapping guns for players and residents
- Rebuilt the weapons locker as an armory screen with carry slots, a pegboard rack, a belongings shelf and a detail panel for the selected gun
- Added a gunstore catalog that now shows your purchase, fitted parts, taxes and remaining balance

### Interface
- Added a Music slider to the audio settings
- Added the SKALETECH loading screen with ten Paradiso backgrounds, ten characters and loading tips that give useful advice
- Added an arrest screen: blue police lights, ARRESTED and the officer who took you in. It plays the death sound
- Added police dispatch. When a crime is reported and players are the suspect, a radio bulletin now types out the crime, the place and what the witness saw them wearing
- Dispatch now only knows what was reported. A mask hides hair and face, and a weapon is only mentioned if someone saw it
- Added the Brickle, a folding phone with a keypad, an outer screen, three ringtones and all six apps. Number keys now play dial tones

### Gameplay
- Added a DMV photo booth where you can now preview your Paradiso license and take your profile photo
- Added a bank counter where players can now open Checking for $50, then Savings with a $500 transfer
- Added a choice of Cash or Checking for anything under $1,000. Purchases of $1,000 or more now use Checking
- Added roadblocks. From three stars, Officers now put barriers across nearby roads

### Items
- Added safes to apartments. Players can now store cash and items in them
- Added fridges that now keep food
- Added vending machines to the hospital, Union Hall and police station
- Added Fool's Fortune, a jeweler with a glass case. Players can now buy from it, or break the glass
- Added jukeboxes that now light up and play music at the diner and Social Club
- Added dumbbells, sinks and floor lamps that players can now use
- Added a sleep screen where players can now choose how long to rest. Players now climb into bed first
- Added a Shop action and a jewelry conversation to the jeweler
- Added the Brickle to the electronics counter for $100
- Added four cheap starter garments

## Changes

### Interface
- Notices, prompts and conversation choices are now shorter
- The death screen is now red, with a slowing heartbeat at the edges and the killer's name under DEAD
- Changed the title screen to feature the Paradiso coast
- Changed the wardrobe, clothing shop, restaurant and weapons locker to make selections easier to read
- Changed death and arrest scenes to keep the action in view as the titles appear
- Interaction prompts are now a word or two long
- Shortened the options at a home's front door and at the police front desk
- Pocket Cash is now called Cash
- Buttons and lists across menus, shops and settings now make a sound when highlighted or pressed

### Weapons
- Automatic fire now sounds like separate shots instead of one long boom
- Each of the nine gun classes now uses its own ammunition instead of sharing four types

### Gameplay
- Replaced Lower weapon with Dismiss when holding up a resident
- A resident's temperament now changes how likely they are to comply, run or fight back when robbed
- Removed the paid gun upgrade levels. Guns are now improved through parts
- A gun's parts now change its recoil, reload speed, rate of fire, magazine size and noise as well as its accuracy and range
- People hit by a light round now flinch and keep going. Only a serious wound knocks them off balance
- Bullets now sound different hitting concrete, dirt, glass, water, soft furnishings, metal and wood
- Changed deaths so bodies now collapse according to the wound. A shot to the head drops them at once, a shot to the body takes a moment and bleeding out is a slow sink to the ground
- Changed heavy blasts so they now throw pieces that land, roll and leave blood where they fall
- Arterial wounds now spray in pulses, and exit wounds now bleed
- Losing a leg now puts anyone on the ground
- Conversations with residents now play out in the world. They say their line out loud and the replies appear on the interaction prompt, three at a time
- Removed the old dialogue box for conversations with residents
- Loading a save now starts players at their safehouse, at the hospital if they have none, or in their cell if they are in custody
- Players can no longer save while an officer has hold of them or in the middle of a struggle
- A damaged save now falls back to the save before it
- Changed what earns each wanted star. Small crimes now stay at one star, and five or six now takes something extreme
- Changed fines and sentences for eight crimes
- Fines are now paid from Checking only
- Rent and the shop lease are now due every seven days instead of three. Apartment 2B now costs $300 and the shop lease costs $700
- Decreased the weekly bills on owned property
- Death and arrest fees players can't afford are now kept as debt
- Removed balance limits from Checking
- New games now start on Sunday, June 3, 2007
- Street lamps are now warmer and nights keep more of their colour
- Dark skin tones are now easier to see in shade
- New players now start with a Brickle instead of a Pane Phone. Existing saves keep their phones

### NPCs
- Changed building fires so flames cover the outside walls and roof, with a tall column of smoke you can see from streets away
- Residents near each other no longer repeat the same line one after another
- Changed people on fire so the flames spread over their whole body
- Changed fresh blood pools to a deeper, darker red
- Residents' nerve now depends on their temperament as well as their job
- Amateur burglars who find the till empty now turn the shop over looking for anything worth taking
- The Family now passes word of work in person, through one of its own when no Officer is around. They never call or text about it
- Other employers now get in touch a while after the player has earned an offer, and only text players they have met. Anyone standing nearby says it in person
- Hearing about a job from a stranger now adds it to the journal instead of sending a message from someone the player has never met
- Gun crews now hold their ground at range: one holds the line, others lay down covering fire, and the rest swing wide to flank
- Residents now start at home, at work or out for the evening when a save loads
- Residents now keep their own hours for work, meals and sleep
- Residents now find a seat or a clear spot to eat
- Residents now stop, face each other and answer during conversations
- Some residents now take smoke breaks
- Buying at a counter now shows the cash or card changing hands, and the clerk rings it up in the register
- Players and residents now count their cash after using an ATM
- Residents now look along the shelves before they buy
- Residents now buy from vending machines, pick songs on jukeboxes, lift dumbbells and draw cash from ATMs with their own money
- Residents now gather in groups of three or four to talk, take turns and react to whoever is speaking
- Group conversations now change with the weather, the time of day and nearby police activity
- Changed the walk so people now stand taller over each step
- Increased the number of visitors at parks, plazas and the beach on sunny days and decreased it in rain
- The streets are now populated as soon as a game starts and after players sleep
- Police dogs now join a chase at three stars instead of two
- Each of the 19 temperaments now has its own reaction speed, breaking point, first move in a raid and lines
- Bodyguards now fall back with their boss when he leaves and stay with him after losing sight of the shooters
- SWAT now helps search a building when patrol Officers are busy
- Members of the Family, the Kinfolk, Los Demonios and the Yakuza now never report anything to the police. This includes players who join one

### Animals
- Increased dog and cat running speed so pets can now keep up with a sprinting owner
- Players' pets now walk at their side instead of trailing behind
- Animal legs are now shaded so each leg and joint stands apart

### Items
- Changed all 27 base guns so their materials, shapes and handling now vary more across the range
- Changed gunfire so each shot now has a sharper attack and a longer tail
- Picking a lock is now burglary: two stars, a $400 fine and jail time
- Rooms are now brighter during the day
- Beds now have quilts in 15 designs, a folded sheet and a fuller pillow
- Wardrobes and lockers now open when used, and players now reach for ATMs, alarm panels and security computers
- Store shelves now empty as stock sells, and cameras, recorders and alarm panels now show whether they are on
- Changed clothing prices across the shop. The waistcoat is now $495 instead of $1,150, and white tees are now $18 instead of $25
- Clothing and salon supplies now restock after selling out
- Clothing resale value now depends on what the garment cost

## Technical Changes

### Gameplay
- Decreased save file size. Saves from 0.0.1.9 still load
- Guns from older saves keep their light and drop their old upgrade level
- Changed loading so artwork now starts preparing in the menu and the music starts with the reel

## Fixed Bugs

### NPCs
- AE-00939 - Fixed bug where most residents changed activity at the same moment
- AE-00940 - Fixed bug where visitors could appear inside locked homes and get stuck
- AE-00941 - Fixed bug where nearby residents repeated the same line
- AE-00942 - Fixed bug where residents set off for food and turned back before reaching it
- AE-00943 - Fixed bug where workers could stand on the same spot
- AE-00944 - Fixed bug where Officers could wait forever near a suspect's last known position without searching
- AE-00945 - Fixed bug where a medic could reach a patient long before their partner
- AE-00946 - Fixed bug where Officers from different departments could fight each other after a stray shot
- AE-00947 - Fixed bug where wounded people could be left to die while EMS collected bodies
- AE-00948 - Fixed bug where fistfights between residents could end in a death after a knockout
- AE-00949 - Fixed bug where burglars could give up because of an Officer nowhere near the building
- AE-00950 - Fixed bug where NPCs aimed firearms too far ahead of anyone running
- AE-00951 - Fixed bug where Officers could shoot a bystander who stepped into their line of fire
- AE-00952 - Fixed bug where the Adler 762 kept firing past its three-round burst
- AE-00953 - Fixed bug where medics holding back from a shooting never said why
- AE-00954 - Fixed bug where residents who pulled a gun on someone nearby gave up and ran off to hide
- AE-00955 - Fixed bug where residents kept eating while being robbed
- AE-00956 - Fixed bug where residents shouting on the phone held it out at arm's length
- AE-00957 - Fixed bug where Officers held their fire when another armed gang member stood near their target
- AE-00958 - Fixed bug where the weapons locker lost track of a gun that had just been taken out
- AE-00959 - Fixed bug where EMS knew about bodies nobody had seen. A casualty is now only called in once a passer-by or an Officer actually finds them
- AE-00960 - Fixed bug where a killer or a Family member could be the one who reported a body
- AE-00961 - Fixed bug where Family members ran off, hid or went home in the middle of a gunfight
- AE-00962 - Fixed bug where Officers went at a gang that was shooting at them with batons
- AE-00963 - Fixed bug where squads with guns marched up to point-blank range instead of holding their distance
- AE-00964 - Fixed bug where people in a crew never formed up because they couldn't see the partner standing beside them
- AE-00965 - Fixed bug where players couldn't pick up a weapon knocked from someone's hand while that person lay on top of it
- AE-00966 - Fixed bug where a knocked-down person snatched their weapon back from several metres away the moment they stood up
- AE-00967 - Fixed bug where strangers knew each other's names, and the player's
- AE-00968 - Fixed bug where floating damage numbers and "Disarmed!" text appeared over people
- AE-00969 - Fixed bug where Officers on the move during a gunfight kept their baton out instead of drawing their gun
- AE-00970 - Fixed bug where two people could take cover on the same spot and stand inside each other
- AE-00972 - Fixed bug where residents lost health from smoking their own cigarettes
- AE-00976 - Fixed bug where murders in the city never got a detective
- AE-00977 - Fixed bug where officers could leave a crime scene and never finish the investigation
- AE-00979 - Fixed bug where officers ran for cover until they were shot and never fired back
- AE-00980 - Fixed bug where officers and Family members ignored a partner in a gunfight a few metres away
- AE-00981 - Fixed bug where suspects turned on officers they had never seen
- AE-00982 - Fixed bug where Family members put their guns away in the middle of a gunfight
- AE-00983 - Fixed bug where Family members shot each other in the back during gunfights
- AE-00984 - Fixed bug where detectives missed bloody footprints left before the body was reported
- AE-00985 - Fixed bug where a killer could vanish from the street while police worked the scene
- AE-00986 - Fixed bug where officers ignored a murder because they were still looking into a noise
- AE-00987 - Fixed bug where several bodies in one place tied up every officer in town
- AE-00988 - Fixed bug where a murder suspect was let go as soon as the police report was filed
- AE-00989 - Fixed bug where officers ran into gunfights with their guns holstered or a nightstick in hand
- AE-00990 - Fixed bug where Family members shot straight through passers-by
- AE-00991 - Fixed bug where people disarmed in a gunfight never went back for their gun
- AE-00992 - Fixed bug where flying blood glowed in the dark
- AE-00993 - Fixed bug where people running from a fire shouted that someone was shooting
- AE-00994 - Fixed bug where Family members shot their own crew standing behind a target
- AE-00995 - Fixed bug where a murderer could vanish from the city by walking away from the scene
- AE-00996 - Fixed bug where witnesses reported crimes in broken wording such as "armed_assault"
- AE-00997 - Fixed bug where people who survived an attack said they had been killed
- AE-00998 - Fixed bug where police shot bystanders standing far behind a suspect
- AE-00999 - Fixed bug where officers firing in a hurry could hit their own partners
- AE-01000 - Fixed bug where paramedics panicked and begged like bystanders during a shooting
- AE-01001 - Fixed bug where police restarted their search and called for every unit again for each body at the same scene
- AE-01002 - Fixed bug where officers could keep shooting toward other officers after a suspect went down
- AE-01003 - Fixed bug where onlookers could stand right on top of an arrest
- AE-01004 - Fixed bug where police shot past people they had already handcuffed as if they weren't there
- AE-01005 - Fixed bug where a crowd wouldn't step back when a suspect was walked toward them
- AE-01006 - Fixed bug where paramedics collecting a body ignored someone still alive at the same scene
- AE-01007 - Fixed bug where a squad leader ordered a flank and nobody went
- AE-01008 - Fixed bug where armed people who had just been shot stood in the open instead of getting to cover
- AE-01009 - Fixed bug where items inside a dead person's bag weren't accounted for when the body was cleared
- AE-01010 - Fixed bug where a dropped weapon could vanish if its owner left the city while knocked down
- AE-01011 - Fixed bug where a paramedic in the middle of a chat didn't call out a death
- AE-01012 - Fixed bug where police ordered paramedics away from the scene they were working
- AE-01013 - Fixed bug where an officer could stay at an empty spot forever after an arrest was over
- AE-01014 - Fixed bug where Officers shot people who had given up or were running away unarmed because a friend had fired at Police
- AE-01015 - Fixed bug where gang members and people in handcuffs called for the Police after finding a body
- AE-01016 - Fixed bug where residents could stand back up after losing a leg
- AE-01017 - Fixed bug where a person who bled out was shoved across the ground as they died
- AE-01018 - Fixed bug where bodies could be thrown away from walls and stairs
- AE-01019 - Fixed bug where arrested residents wore a prison jumpsuit before they were booked
- AE-01023 - Fixed bug where witnesses never reported robberies
- AE-01026 - Fixed bug where Officers drew their guns again while breaching a door
- AE-01041 - Fixed bug where NPCs stopped to gossip or mourn in the middle of a gunfight
- AE-01042 - Fixed bug where gang members told on their own crew and shouted for the police
- AE-01043 - Fixed bug where part of a crew stood idle while the rest were being shot at
- AE-01044 - Fixed bug where knees jerked when anyone broke into a run
- AE-01045 - Fixed bug where police and SWAT shot people at a gang house who hadn't joined the fight
- AE-01046 - Fixed bug where SWAT officers stopped to question bystanders in the middle of a raid
- AE-01047 - Fixed bug where SWAT officers left their place at a locked door before it was breached
- AE-01048 - Fixed bug where knees spun round when anyone climbed through a window or vaulted a fence
- AE-01049 - Fixed bug where SWAT officers could swing a ram without being at the door
- AE-01050 - Fixed bug where a gang didn't hear about a raid on its house if the shooting started before the knock
- AE-01051 - Fixed bug where killings during a rampage didn't add to the shooter's wanted level
- AE-01052 - Fixed bug where officers kept guarding a crime scene or street corner while someone was shooting nearby
- AE-01053 - Fixed bug where residents stayed in hiding from a killer who was already in handcuffs
- AE-01054 - Fixed bug where a SWAT officer stood over a wounded suspect instead of breaching the door
- AE-01055 - Fixed bug where gangs ran to new positions before firing in an ambush
- AE-01056 - Fixed bug where a SWAT officer could swing the ram off to the side of a door
- AE-01057 - Fixed bug where NPCs could fire a gun they were putting away
- AE-01058 - Fixed bug where a guarded boss only waited for one of his bodyguards before running
- AE-01059 - Fixed bug where customers kept chatting while the store around them was being robbed
- AE-01060 - Fixed bug where officers turned away from a door while stepping up to breach it
- AE-01061 - Fixed bug where bodyguards stopped to replan their route every time their boss moved
- AE-01062 - Fixed bug where officers could charge you with obstruction for working your shift near a crime scene
- AE-01063 - Fixed bug where an officer's body snapped around after a diving takedown
- AE-01064 - Fixed bug where officers sent to search a building waited at the station instead of lining up at the door
- AE-01065 - Fixed bug where raid teams waited half a minute before knocking
- AE-01066 - Fixed bug where teams going in through a window did not line up beside it
- AE-01067 - Fixed bug where building searches stalled while every patrol Officer was busy
- AE-01068 - Fixed bug where dead residents passed on news
- AE-01069 - Fixed bug where residents and gang members gossiped in the middle of a raid
- AE-01070 - Fixed bug where several Officers said the same piece of news at the same moment
- AE-01071 - Fixed bug where Officers kept hunting someone who was already in custody
- AE-01072 - Fixed bug where gang members were locked out of their own compound
- AE-01073 - Fixed bug where people stood still for up to a minute after being sent somewhere new
- AE-01074 - Fixed bug where the breacher's foot snapped after a shotgun breach

### Weapons
- AE-00971 - Fixed bug where the M82 drum machine gun played two gunshots for every round
- AE-00973 - Fixed bug where every window shattered on the first round
- AE-00974 - Fixed bug where bullet holes were too small to see
- AE-00975 - Fixed bug where bullet holes and cracks on walls were drawn upside down
- AE-00978 - Fixed bug where a lost arm left a disc floating by the shoulder and no blood on the clothes
- AE-01020 - Fixed bug where elbows and hands snapped between positions while a gun was put away or picked up
- AE-01031 - Fixed bug where gun purchases drew a weapon on the clerk. Buy & Equip now selects your next draw
- AE-01032 - Fixed bug where shotgun pellets repeatedly launched fallen characters
- AE-01029 - Fixed bug where gun lights did not light up streets or people
- AE-01030 - Fixed bug where gun smoke glowed in the dark
- AE-01035 - Fixed bug where heads tilted and elbows stuck out while aiming
- AE-01036 - Fixed bug where a rifle dangled from one hand while being picked up
- AE-01037 - Fixed bug where Officers pocketed a dropped gun before it hit the ground
- AE-01039 - Fixed bug where muzzle flashes showed as a round glow below the barrel
- AE-01040 - Fixed bug where NPCs shot from a lowered gun while moving

### Gameplay
- AE-01021 - Fixed bug where furniture against some walls faced the wrong way
- AE-01022 - Fixed bug where shooting one person went straight to four stars
- AE-01024 - Fixed bug where wanted stars could not rise during a search
- AE-01025 - Fixed bug where robbing one register counted as many small thefts
- AE-01027 - Fixed bug where a dotted pattern covered the night sky
- AE-01028 - Fixed bug where rain left puddles indoors
- AE-01033 - Fixed bug where blood dripped outside narrower limbs and torsos
- AE-01034 - Fixed bug where the arrest title went missing during booking
- AE-01038 - Fixed bug where a robbed clerk stopped short of the register and handed over their own cash instead
- AE-01075 - Fixed bug where loading a save left a compound's crates in the street without its building
- AE-01076 - Fixed bug where street lamps placed after loading never lit up
- AE-01077 - Fixed bug where the breacher stayed in the doorway while their own charge went off
- AE-01078 - Fixed bug where suspects kept their hands up for up to a minute with no Officer left to arrest them
- AE-01079 - Fixed bug where gang members filmed fights at their own compound
- AE-01080 - Fixed bug where Officers ignored nearby gunfights that nobody had reported
- AE-01081 - Fixed bug where the loading screen music was silent
- AE-01082 - Fixed bug where a body blocked picking up the gun dropped beside it
- AE-01083 - Fixed bug where NPCs kept fighting and watching players who used the invisible command
# Alpha 0.0.1.9 - Room to Fall

Developer: Shadow

## New Features

### Gameplay
- Added 25 furniture models for homes and workplaces
- Added Pet and Scold to KLASP for cats and dogs. Moving interrupts the gesture
- Added a locker screen so players can now preview firearms before moving them
- Added magazine bars so players can now check loaded rounds while choosing a firearm
- Added a flashlight option for compatible firearms

### NPCs
- Added more homes and workplaces so local residents now have beds and shifts
- Added conversations that now change with the weather, time of day and injuries
- Added police reactions to dropping a weapon in sight of an officer

## Changes

### Gameplay
- Updated Tropica?s sky and sea colors throughout the day, reduced morning haze and shortened rain streaks
- Menus and inventory actions now use recorded sound effects
- Blood drips follow moving wounds and reach the ground before pooling. Shallow hits leave less blood
- Smoothed leaning around cover, chaining punches and breaking free from grabs
- Changed the weapon selector so pink now marks the highlighted slot and green marks the current one
- Changed body searches so one key now shows both actions side by side. Tap for cash or hold to search
- Changed blood pools so nearby drops from the same wound now spread together
- Changed phone controls so players can now select contacts and photos directly

### NPCs
- Eyewitnesses can describe a killing during an emergency call. People who only discover the body report the scene anonymously
- Newly issued police and military firearms include a weapon light
- Medics regroup on approach to a patient and wait outside danger areas and explain when injuries prevent revival
- Changed robbery reactions so injured people now weigh the distance to the weapon when deciding whether to resist

## Technical Changes

### NPCs
- Changed falls so arms now give briefly after ground contact

## Fixed Bugs

### Gameplay
- AE-00931 - Fixed bug where punches could pass through glass
- AE-00932 - Fixed bug where damaged shelves switched models
- AE-00937 - Fixed bug where a knockout could leave dodge protection active
- AE-00938 - Fixed bug where closing a device could play the main menu sound

### NPCs
- AE-00933 - Fixed bug where lightly equipped bodies sank in the open ocean
- AE-00934 - Fixed bug where a small wound could delay bleeding from a larger one
- AE-00935 - Fixed bug where officers with free hands left their baton in their pack during a confrontation
- AE-00936 - Fixed bug where soldiers could be reported for assault while engaging their assigned suspect during an authorized emergency

# Alpha 0.0.1.8 - A Lot to Unpack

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
