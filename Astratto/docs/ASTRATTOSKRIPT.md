# AstrattoSkript, KMPYLR and SERVELLO

How missions and cutscenes get written, compiled and played. For every developer at both studios. Written by Hoodie, 28 December 2026, for engine interface 2.13.

- **AstrattoSkript** is the language. Missions are plain text files that end in `.skript`.
- **KMPYLR** is the compiler. It reads the text, finds the mistakes and writes one small binary file, `main.ask`.
- **SERVELLO** is the machine inside the Astratto Engine that plays `main.ask`.

The six `AstrattoSkriptExample` files in `Asset Queue` are the standard for how a script looks. They compile exactly the way they are. If one ever doesn't, the compiler is wrong and not the example.

## Contents

1. [Your first mission](#1-your-first-mission)
2. [How a mission is put together](#2-how-a-mission-is-put-together)
3. [The language](#3-the-language)
4. [Time](#4-time)
5. [People and orders](#5-people-and-orders)
6. [Cutscenes](#6-cutscenes)
7. [What's on the screen](#7-whats-on-the-screen)
8. [What cleans itself up](#8-what-cleans-itself-up)
9. [KMPYLR](#9-kmpylr)
10. [SERVELLO](#10-servello)
11. [Adding a command](#11-adding-a-command)
12. [What the game hasn't got yet](#12-what-the-game-hasnt-got-yet)
13. [Testing](#13-testing)
14. [Another map, another game](#14-another-map-another-game)

## 1. Your first mission

Make `game/src/main/missions/coffee.skript`:

```
MISSION_START
SCRIPT_NAME coffee

GOSUB mission_start_coffee
IF HAS_DEATHARREST_BEEN_EXECUTED
	GOSUB mission_failed_coffee
ENDIF
GOSUB mission_cleanup_coffee
MISSION_END

{
VAR_INT coffee_blip

mission_start_coffee:
flag_player_on_mission = 1
WAIT 0

ADD_BLIP_FOR_COORD 226.0 233.0 -100.0 coffee_blip
PRINT_NOW COF_1 5000 1

WHILE NOT LOCATE_PLAYER_ON_FOOT_3D player1 226.0 233.0 -100.0 2.0 2.0 2.0 TRUE
	WAIT 0
ENDWHILE

PRINT_BIG COF_2 4000 1
ADD_SCORE player1 5
RETURN

mission_failed_coffee:
PRINT_BIG COF_3 4000 1
RETURN

mission_cleanup_coffee:
flag_player_on_mission = 0
REMOVE_BLIP coffee_blip
RETURN
}
```

The words go in `game/src/main/missions/text/COFFEE.txt`, a key and the line under it. They reach the game as `data/lines.json`, next to `main.ask`:

```
[COF_1]
Get to the ~y~fountain~w~.
[COF_2]
Five bucks. Don't spend it all.
[COF_3]
Mission failed
```

Then run `bash game/tools/quick/compile.sh`. New files are picked up by themselves. The game starts the mission by its `SCRIPT_NAME`: `city.story.run("coffee")` in Java, or `START_NEW_SCRIPT mission_start_coffee` from another script.

## 2. How a mission is put together

1. The top part, from `MISSION_START` to `MISSION_END`, is always the same shape. It calls the mission, then what happens if it failed, then the cleanup.
2. The part between `{` and `}` is the mission. Variables that start with `LVAR` only exist in there.
3. When the player dies or gets arrested, the machine drops whatever the mission was doing and goes back to right after the first `GOSUB`. `HAS_DEATHARREST_BEEN_EXECUTED` is true then. That's why cleanup always runs, and why it's a `GOSUB` of its own.
4. `player1` and `scplayer` are both the player. The game fills them in. `player1` is for `..._PLAYER_...` commands and `scplayer` for `..._CHAR_...` commands, and either works in both.

`main.skript` always comes first. Shared variables are declared there. The other files follow in alphabetical order.

## 3. The language

| | |
|---|---|
| One command a line | `WAIT 1000` |
| Comments | `// to the end of the line` |
| Capitals | Don't matter anywhere. The examples write commands in capitals and names in small letters |
| Labels | `mission_start_coffee:` on a line of its own |
| Indenting | Up to you. The examples use tabs |

### Variables

| Declaration | What it holds | Who sees it |
|---|---|---|
| `VAR_INT a b` | whole numbers | every script, and it's saved |
| `VAR_FLOAT x` | decimals | every script, and it's saved |
| `VAR_TEXT_LABEL $line` | a line of text | every script, and it's saved |
| `LVAR_INT`, `LVAR_FLOAT`, `LVAR_TEXT_LABEL` | the same three | only this script, between `{` and `}` |

- Put a number in brackets for a row of them: `VAR_INT guard[8]`. Then `guard[0]` to `guard[7]`, or `guard[i]`. The machine stops a script that asks for one past the end.
- Text variables have a `$` in front: `$line = INTB_A`.
- A shared whole number works without a declaration, as soon as something puts a value in it. Declare it anyway.
- A script gets up to 1024 variables of its own.
- `TIMERA` and `TIMERB` belong to each script and count thousandths of a second by themselves. Set one to 0 and ask it later.

### Sums

```
count = 5
count ++
count += 2
total = count * 3
x +=@ 0.5        // half a unit a second, however fast the game runs
x_float =# count // whole number to decimal, or back
```

One sum a line. `a = b + c * d` takes two lines.

### Questions

```
IF cs_time > 5000
AND NOT IS_CHAR_DEAD guard[0]
	PRINT_NOW COF_1 3000 1
ELSE
	WAIT 0
ENDIF
```

- Up to 8 questions, each on its own line. All joined with `AND` or all with `OR`, never both. Put the other kind in an `IF` of its own.
- `NOT` goes in front of any question.
- `=`, `<`, `>`, `<=` and `>=` compare numbers.

### Loops and choices

```
WHILE NOT HAS_CHAR_ARRIVED luau_girl
	WAIT 0
ENDWHILE

REPEAT 8 i
	DELETE_CHAR guard[i]
ENDREPEAT

SWITCH mood
	CASE 0
		PRINT_NOW COF_1 3000 1
		BREAK
	CASE 1
	CASE 2
		PRINT_NOW COF_2 3000 1
		BREAK
	DEFAULT
		BREAK
ENDSWITCH
```

`REPEAT 8 i` counts `i` from 0 to 7. `BREAK` leaves the closest loop or `SWITCH`.

### Going places

| | |
|---|---|
| `GOTO label` | Go there |
| `GOSUB label` | Go there, come back at `RETURN`. 16 deep at the most |
| `START_NEW_SCRIPT label a b` | Another script starts next to this one. `a` and `b` land in its first own variables. 64 can run at once |
| `TERMINATE_THIS_SCRIPT` | This one's done |
| `MISSION_HAS_FINISHED`, `MISSION_HAS_FAILED` | Tells the game how it went |

### Places and directions

- Coordinates go `X Y Z` with **Z up**. X is the map's x, Y is the map's z, Z is the height.
- A Z of -100.0 means on the ground there.
- Headings are degrees: 0 is north, 90 west, 180 south, 270 east.

## 4. Time

Times are in thousandths of a second. Speeds are metres a second.

`WAIT 0` gives the rest of the game its turn and carries on at the next tick. **Every loop needs one.** KMPYLR warns about a loop without it. If one gets through, the machine stops that script after 10,000 commands in one tick, so the game doesn't freeze.

Scripts run at the game's own pace. When the game is paused, so are they.

## 5. People and orders

`CREATE_CHAR` hires somebody and gives you a number for them. They're real residents with the town's own AI, so an order is an errand: they find their own way, and they still duck when somebody shoots.

```
CREATE_CHAR PEDTYPE_GANG_MAFIA soldato 190.0 243.0 -100.0 guard[0]
GIVE_WEAPON_TO_CHAR guard[0] WEAPONTYPE_PISTOL 60
SET_CHAR_THREAT_SEARCH guard[0] THREAT_PLAYER1
TASK_GO_STRAIGHT_TO_COORD guard[0] 200.0 244.0 -100.0 PEDMOVE_WALK 20000
```

- The second word is how they're dressed: a name from `people` in `data/stages.json`. A name that isn't in there gets somebody ordinary of that kind.
- Orders in a row: `OPEN_SEQUENCE_TASK`, the orders with -1 instead of a person, `CLOSE_SEQUENCE_TASK`, then `PERFORM_SEQUENCE_TASK`.
- `GET_SCRIPT_TASK_STATUS` gives `FINISHED_TASK` when they're through.
- `MARK_CHAR_AS_NO_LONGER_NEEDED` lets them go. They walk off and leave when nobody's looking. `DELETE_CHAR` takes them away on the spot.

## 6. Cutscenes

The intro, `missions/intro.skript`, is the example to copy. A scene goes like this:

```
SET_PLAYER_CONTROL player1 OFF
SWITCH_WIDESCREEN ON
LOAD_CUTSCENE INTRO
SET_AREA_VISIBLE VIS_ARRIVAL
WHILE NOT HAS_CUTSCENE_LOADED
	WAIT 0
ENDWHILE
SET_CHAR_AT_MARK scplayer ramp
CREATE_CUTSCENE_CHAR luaugirl luau_spot luau_girl
START_CUTSCENE

DO_FADE 700 FADE_IN
SET_CHAR_OBJ_GOTO_MARK scplayer meet 1.6
...
CLEAR_CUTSCENE
SET_PLAYER_CONTROL player1 ON
```

**Sets.** `data/stages.json` has the blocks, marks and people. `SET_AREA_VISIBLE VIS_NAME` puts a set up and goes there. `REQUEST_IPL name` puts one up without going there, `REMOVE_IPL name` takes it down. Everything's put back the way it was at the end.

**Marks** are spots on a set, measured from its middle: right, away from the camera, and which way to face. Scripts use their names, so the same scene plays on any map.

**Timing.** `GET_CUTSCENE_TIME cs_time` gives the thousandths since `START_CUTSCENE`. The intro waits for a time with a small `GOSUB`, or for somebody to arrive with `HAS_CHAR_ARRIVED`.

**People.** Move them with `SET_CHAR_OBJ_GOTO_MARK who mark speed`. Give them a face with `SET_CHAR_MOOD`, a body with `SET_CHAR_ACT`, something to hold with `SET_CHAR_PROP`. `CHAR_LOOK_AT_CHAR`, `TURN_CHAR_TO_FACE_CHAR`, `CHAR_NOD` and `CHAR_GESTURE` do the small things.

**Talking.** Anybody can, the player too, in the same bubbles and voices as the street:

```
CHAR_SAY luau_girl INT_A scplayer 2300     // who, which line, to whom (0 for nobody), how long
CHAR_SHOUT luau_girl INT_M scplayer 1900
CHAR_WHISPER, CHAR_THINK                   // same four
```

**Camera.** Four ways, in the order to try them:

| | |
|---|---|
| `FOLLOW_CHAR_WITH_CAMERA who far up swing lens ms` | One take behind, beside or in front of somebody walking. swing 0 is behind, 90 on their right, 180 in front. It eases from the last one over ms, and stays out of walls |
| `POINT_CAMERA_AT_CHAR who size angle move ms` | AstrattoCam finds the shot. Sizes `WIDE FULL MEDIUM CLOSE`, angles `FRONT THREE_QUARTER SIDE BACK ANY`, moves `STILL PUSH PULL TRACK RISE ARC HAND` |
| `SET_FIXED_CAMERA name`, `MOVE_CAMERA_TO name ms` | A camera you put on the set yourself |
| `SET_FIXED_CAMERA_POSITION`, `POINT_CAMERA_AT_POINT` | By coordinates |

`MOVE_CAMERA_BEHIND_PLAYER ms` ends a scene without a cut: the picture eases into the spot the game's own camera has.

**Somewhere else without a cut.** `CARRY_CUTSCENE_TO_AREA VIS_NAME who` moves somebody and the camera to the same spot on another set, still walking. If the two sets look the same from there, nobody can tell. The intro does it in a hallway with the door shut.

**Skipping.** Nothing to do for it. Space, Enter or Esc, and the script runs to its own end in one go without showing anything. The player ends up where the scene would've left them.

**Director mode** (pause menu) makes films by hand. Saving one writes `films/NAME.json` and a `NAME.skript` that plays it. Put the first in `data/films` and the second in `missions`.

## 7. What's on the screen

| | |
|---|---|
| `PRINT_NOW key ms 1` | A line at the bottom, right away |
| `PRINT key ms 1` | The same, after the one that's up |
| `PRINT_BIG key ms 1` | Big, in the middle |
| `PRINT_HELP key` | A tip in the corner |
| `DISPLAY_ONSCREEN_TIMER_WITH_STRING variable TIMER_DOWN key` | A clock that counts a shared variable down |
| `DISPLAY_ONSCREEN_COUNTER_WITH_STRING variable COUNTER_DISPLAY_NUMBER key` | A number, or a bar |
| `ADD_BLIP_FOR_COORD`, `ADD_BLIP_FOR_CHAR` | A dot on the radar and the map |

## 8. What cleans itself up

If a script ends or breaks, the game gives back what it was holding: the player's control, whether they can be seen, whether everybody ignores them, the camera, the fade, the weather, how busy the street is, the speed of time. Write the cleanup anyway. This is for the day somebody forgets.

Saving in the middle of a mission works. People, dots, timers and orders come back. If a mission changed since the save, its shared variables stay and it starts over. A running cutscene counts as seen when you save.

## 9. KMPYLR

`Astratto/tools/askript/kmpylr.py`. `compile.sh` runs it for you. By hand:

```
bash game/tools/quick/skript.sh
```

It goes over everything twice. The first pass finds where every label ends up, the second writes the numbers. It names every mistake in every file with its line, and guesses what you meant:

```
coffee.skript:23: nobody knows PRINT_NWO, you mean PRINT_NOW?
```

These compile and would only bite later, so it warns, and a warning stops our build:

- a loop nobody waits in
- a `RETURN` a script can walk into without a `GOSUB`
- a script that can run off its end
- lines nothing ever gets to

`--list` shows the finished commands. `Astratto/tools/askript/FORMAT.md` has `main.ask` byte by byte.

## 10. SERVELLO

In the engine, in C++: `Astratto/native/src/script`. From Java it's `astratto.script.Servello`. There's a second one in Python, `servello.py`, for testing without the game.

SERVELLO never calls the game. It runs until a script wants something it can't do itself, hands that over, and waits for the answer:

| Answer | |
|---|---|
| `YES` | Done, or true. Results go back with it |
| `NO` | False |
| `HOLD` | Not yet. The script stays where it is and asks again next tick |

So one slow command never holds up a frame, and the engine doesn't have to know anything about DarkProject.

| Limit | |
|---|---|
| Scripts at once | 64 |
| `GOSUB` deep | 16 |
| Values a command takes | 16 |
| Commands a script gets in one tick | 10,000 |

A script that goes over a limit or asks for something impossible is stopped by itself, with its file and line in the log as `[Story]`. The others keep going.

## 11. Adding a command

1. Give it a line in `game/src/main/missions/commands.json`: a name, the next free number from 0100 up, and what it takes.
2. Write what it does in Java: scenes in `dark/story/Stage.java`, people in `Hired.java`, everything else in `Story.java`.
3. Compile. If one of the two is missing, the game says which when it loads.

```
"CHAR_NOD": {"code": "013A", "args": ["value"]}
```
```
show(does, "CHAR_NOD", c -> part(c, 0).a.nodAt = g.time);
```

| args | |
|---|---|
| `value` | a number or a variable |
| `out` | a variable the command fills in, with `c.give(i, n)` |
| `text`, `name` | a word as it stands. `name` can also be a number or a constant |
| `key` | a line out of `missions/text` |
| `watch` | a shared variable the game keeps an eye on |
| `label` | a place in the script |
| a list's name, like `WEAPONTYPE` | one word out of that list in `_words` |

`"cond": true` makes it a question. `"also"` is a second way to write the same command. Never change or reuse a number that's been in a released version.

`COMMANDS.md`, next to KMPYLR, lists every command. `python commands.py` writes it again after you've added one.

## 12. What the game hasn't got yet

The language knows more than the game can do. Cars, trains, garages, recorded voice lines and a few more aren't in DarkProject, so their commands have a `"later"` in `commands.json` that says why. A mission that uses one still compiles and still plays. The command does nothing, questions get a no, and the log says once what's missing. KMPYLR lists those lines when it compiles.

When the thing exists, write the command, take the `"later"` out, and every script that was waiting for it works.

## 13. Testing

| | |
|---|---|
| `python Astratto/tools/askript/test.py` | The language and the Python machine, about 20 seconds |
| the same with the path to `servello_play.exe` | Both machines, step by step, with made-up scripts and damaged files |
| `quick/city.sh NAME storyMachine` | Counting, saving, loading, a broken script |
| `quick/skript.sh examples`, then `quick/city.sh NAME storyExamples` | The six examples in the real game |
| `quick/city.sh NAME storyIntro` | The intro on film |
| `quick/city.sh NAME storyTorture` | The intro skipped at bad moments, saved halfway, at night, in a storm, in a crowd |

Check every walking line for lamps, walls and other people **before** you put somebody on it. `python game/tools/walk.py` walks a scene through the map without the game and names everything anybody bumps into.

## 14. Another map, another game

**PARADISO** needs one line for each set under `maps` in `data/stages.json`: x, z and which way is away. The script, the marks and the people stay the same.

**Another game** on the Astratto Engine brings its own `commands.json` and its own Java. KMPYLR, SERVELLO and everything below number 0100 come with the engine.
