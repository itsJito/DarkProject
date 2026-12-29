# Every command

Written by `commands.py`, don't change it by hand. What the words in the third column mean is in `Astratto/docs/ASTRATTOSKRIPT.md`, chapter 11.

## The machine's own (15)

| Command | Number | Takes | Question |
|---|---|---|---|
| `GENERATE_RANDOM_INT_IN_RANGE` | 0058 | `value value out` |  |
| `GET_GAME_TIMER` | 0067 | `out` |  |
| `GOSUB` | 0050 | `label` |  |
| `GOTO` | 0002 | `label` |  |
| `HAS_DEATHARREST_BEEN_EXECUTED` | 0066 | nothing | yes |
| `MISSION_END` | 0065 | nothing |  |
| `MISSION_HAS_FAILED` | 0062 | `mission` |  |
| `MISSION_HAS_FINISHED` | 0061 | `mission` |  |
| `MISSION_START` | 0060 | `mission` |  |
| `RETURN` | 0051 | nothing |  |
| `SCRIPT_NAME` | 0063 | `text` |  |
| `START_NEW_SCRIPT` | 004F | `label rest` |  |
| `TERMINATE_ALL_SCRIPTS_WITH_THIS_NAME` | 0064 | `text` |  |
| `TERMINATE_THIS_SCRIPT` | 0000 | nothing |  |
| `WAIT` | 0001 | `value` |  |

## The game's (236)

| Command | Number | Takes | Question |
|---|---|---|---|
| `ADD_BLIP_FOR_CHAR` | 016E | `value out` |  |
| `ADD_BLIP_FOR_COORD` | 016D | `value value value out` |  |
| `ADD_BLIP_FOR_PICKUP` | 01B9 | `value out` |  |
| `ADD_EXPLOSION` | 01B2 | `value value value EXPLOSION` |  |
| `ADD_EXPLOSION_VARIABLE_SHAKE` | 01BB | `value value value EXPLOSION value` |  |
| `ADD_SCORE` | 0152 | `value value` |  |
| `ADD_SHORT_RANGE_SPRITE_BLIP_FOR_CONTACT_POINT` | 01BC | `value value value text out` |  |
| `ADD_SHORT_RANGE_SPRITE_BLIP_FOR_COORD` | 016F | `value value value text out` |  |
| `ADD_SPRITE_BLIP_FOR_CONTACT_POINT` | 0123 | `value value value text out` |  |
| `ALTER_WANTED_LEVEL` | 014B | `value value` |  |
| `ALTER_WANTED_LEVEL_NO_DROP` | 014C | `value value` |  |
| `CARRY_CUTSCENE_TO_AREA` | 02D0 | `text value` |  |
| `CHANGE_BLIP_DISPLAY` | 01CB | `value BLIP_DISPLAY` |  |
| `CHAR_GESTURE` | 02D5 | `value text` |  |
| `CHAR_LOOK_AT_CHAR` | 0139 | `value value value` |  |
| `CHAR_NOD` | 013C | `value` |  |
| `CHAR_SAY` | 02D1 | `value key value value` |  |
| `CHAR_SHOUT` | 02D2 | `value key value value` |  |
| `CHAR_THINK` | 02D4 | `value key value value` |  |
| `CHAR_WHISPER` | 02D3 | `value key value value` |  |
| `CLEAR_ALL_CHAR_ANIMS` | 018B | `value` |  |
| `CLEAR_AREA` | 0160 | `value value value value value` |  |
| `CLEAR_AREA_OF_CHARS` | 0161 | `value value value value value value` |  |
| `CLEAR_CHAR_TASKS` | 01CF | `value` |  |
| `CLEAR_CHAR_TASKS_IMMEDIATELY` | 01D0 | `value` |  |
| `CLEAR_CHAR_THREAT_SEARCH` | 0177 | `value` |  |
| `CLEAR_CUTSCENE` | 011A | nothing |  |
| `CLEAR_HELP` | 01D1 | nothing |  |
| `CLEAR_ONSCREEN_COUNTER` | 01D2 | `watch` |  |
| `CLEAR_ONSCREEN_TIMER` | 01D3 | `watch` |  |
| `CLEAR_PRINTS` | 0120 | nothing |  |
| `CLEAR_SEQUENCE_TASK` | 01D4 | `value` |  |
| `CLEAR_THIS_PRINT` | 0145 | `key` |  |
| `CLEAR_WANTED_LEVEL` | 014A | `value` |  |
| `CLOSE_SEQUENCE_TASK` | 01D6 | `value` |  |
| `COS` | 01D9 | `value out` |  |
| `CREATE_CHAR` | 0171 | `PEDTYPE text value value value out` |  |
| `CREATE_CUTSCENE_CHAR` | 0130 | `text text out` |  |
| `CREATE_CUTSCENE_OBJECT` | 0115 | `text out` |  |
| `CREATE_PICKUP` | 01E3 | `text PICKUP value value value out` |  |
| `CREATE_PICKUP_WITH_AMMO` | 01E4 | `text PICKUP value value value value out` |  |
| `DELETE_CHAR` | 0131 | `value` |  |
| `DISABLE_CHAR_SPEECH` | 01EC | `value value` |  |
| `DISPLAY_ONSCREEN_COUNTER_WITH_STRING` | 01ED | `watch COUNTER_DISPLAY key` |  |
| `DISPLAY_ONSCREEN_TIMER_WITH_STRING` | 01EE | `watch TIMER key` |  |
| `DOES_BLIP_EXIST` | 01EF | `value` | yes |
| `DOES_CHAR_EXIST` | 01F0 | `value` | yes |
| `DO_FADE` | 011B | `value value` |  |
| `DRESS_CHAR` | 0158 | `value` |  |
| `ENABLE_CHAR_SPEECH` | 01F3 | `value` |  |
| `EXPLODE_CHAR_HEAD` | 018F | `value` |  |
| `FOLLOW_CHAR_WITH_CAMERA` | 02D7 | `value value value value value value` |  |
| `FORCE_WEATHER_NOW` | 0125 | `value` |  |
| `FREEZE_CHAR_POSITION` | 01F9 | `value value` |  |
| `GENERATE_RANDOM_FLOAT_IN_RANGE` | 01FB | `value value out` |  |
| `GET_ACTIVE_CAMERA_COORDINATES` | 01FC | `out out out` |  |
| `GET_AREA_VISIBLE` | 01FD | `out` |  |
| `GET_CHAR_COORDINATES` | 0204 | `value out out out` |  |
| `GET_CHAR_HEALTH` | 0205 | `value out` |  |
| `GET_CUTSCENE_TIME` | 0118 | `out` |  |
| `GET_DISTANCE_BETWEEN_COORDS_2D` | 0207 | `value value value value out` |  |
| `GET_FADING_STATUS` | 011C | nothing | yes |
| `GET_PLAYER_CHAR` | 0174 | `value out` |  |
| `GET_PLAYER_COORDINATES` | 0175 | `value out out out` |  |
| `GET_RANDOM_COP_IN_AREA` | 0170 | `value value value value value value value value value out` |  |
| `GET_SCRIPT_TASK_STATUS` | 020B | `value text out` |  |
| `GIVE_WEAPON_TO_CHAR` | 017E | `value WEAPONTYPE value` |  |
| `HAS_ANIMATION_LOADED` | 020C | `text` | yes |
| `HAS_CHAR_ARRIVED` | 0135 | `value` | yes |
| `HAS_CHAR_BEEN_DAMAGED_BY_CHAR` | 020F | `value value` | yes |
| `HAS_CHAR_SPOTTED_CHAR` | 0210 | `value value` | yes |
| `HAS_CUTSCENE_FINISHED` | 0119 | nothing | yes |
| `HAS_CUTSCENE_LOADED` | 0211 | nothing | yes |
| `HAS_MODEL_LOADED` | 010E | `text` | yes |
| `HAS_MUSIC_LOADED` | 0141 | `text` | yes |
| `HAS_PICKUP_BEEN_COLLECTED` | 0213 | `value` | yes |
| `HAS_SPECIAL_CHARACTER_LOADED` | 010B | `value` | yes |
| `IS_AREA_OCCUPIED` | 01A7 | `value value value value value value value value value value value` | yes |
| `IS_CHAR_DEAD` | 0155 | `value` | yes |
| `IS_CHAR_IN_AREA_2D` | 01A6 | `value value value value value value` | yes |
| `IS_CHAR_IN_AREA_3D` | 0217 | `value value value value value value value value` | yes |
| `IS_CHAR_IN_PLAYERS_GROUP` | 0184 | `value value` | yes |
| `IS_CHAR_MODEL` | 018C | `value text` | yes |
| `IS_CHAR_ON_SCREEN` | 0219 | `value` | yes |
| `IS_CHAR_PLAYING_ANIM` | 021A | `value text` | yes |
| `IS_CHAR_TALKING` | 021F | `value` | yes |
| `IS_CHAR_TOUCHING_CHAR` | 0220 | `value value` | yes |
| `IS_PLAYER_DEAD` | 0156 | `value` | yes |
| `IS_PLAYER_IN_AREA_2D` | 01A4 | `value value value value value value` | yes |
| `IS_PLAYER_IN_AREA_3D` | 01A5 | `value value value value value value value value` | yes |
| `IS_PLAYER_PLAYING` | 0223 | `value` | yes |
| `IS_PLAYER_WEARING` | 0159 | `value text` | yes |
| `IS_POINT_ON_SCREEN` | 01A8 | `value value value value` | yes |
| `IS_SKIP_CUTSCENE_BUTTON_PRESSED` | 0225 | nothing | yes |
| `IS_WANTED_LEVEL_GREATER` | 014E | `value value` | yes |
| `LEAVE_GROUP` | 0183 | `value` |  |
| `LOAD_ALL_MODELS_NOW` | 0110 | nothing |  |
| `LOAD_CUTSCENE` | 0112 | `text` |  |
| `LOAD_MISSION_TEXT` | 0109 | `text` |  |
| `LOAD_MUSIC` | 0140 | `text` |  |
| `LOAD_SCENE` | 0111 | `value value value` |  |
| `LOAD_SCENE_IN_DIRECTION` | 0228 | `value value value value` |  |
| `LOAD_SPECIAL_CHARACTER` | 010A | `value text` |  |
| `LOAD_SPECIAL_MODEL` | 010D | `text text` |  |
| `LOCATE_CHAR_ANY_MEANS_2D` | 022B | `value value value value value value` | yes |
| `LOCATE_CHAR_ANY_MEANS_3D` | 022C | `value value value value value value value value` | yes |
| `LOCATE_CHAR_ANY_MEANS_CHAR_2D` | 022E | `value value value value value` | yes |
| `LOCATE_CHAR_ANY_MEANS_CHAR_3D` | 022F | `value value value value value value` | yes |
| `LOCATE_CHAR_AT_MARK` | 0136 | `value text value` | yes |
| `LOCATE_CHAR_ON_FOOT_2D` | 01AD | `value value value value value value` | yes |
| `LOCATE_PLAYER_ANY_MEANS_3D` | 01A9 | `value value value value value value value value` | yes |
| `LOCATE_PLAYER_ANY_MEANS_CHAR_3D` | 01AC | `value value value value value value` | yes |
| `LOCATE_PLAYER_ON_FOOT_3D` | 01AA | `value value value value value value value value` | yes |
| `LOCATE_STOPPED_CHAR_ON_FOOT_2D` | 0231 | `value value value value value value` | yes |
| `LOCATE_STOPPED_PLAYER_ON_FOOT_3D` | 01AB | `value value value value value value value value` | yes |
| `MAKE_PLAYER_SAFE_FOR_CUTSCENE` | 0233 | `value` |  |
| `MARK_CHAR_AS_NO_LONGER_NEEDED` | 018D | `value` |  |
| `MARK_MODEL_AS_NO_LONGER_NEEDED` | 010F | `text` |  |
| `MOVE_CAMERA_BEHIND_PLAYER` | 012B | `value` |  |
| `MOVE_CAMERA_TO` | 012D | `text value` |  |
| `OPEN_SEQUENCE_TASK` | 0238 | `out` |  |
| `PERFORM_SEQUENCE_TASK` | 023A | `value value` |  |
| `PLAYER_MADE_PROGRESS` | 0121 | `value` |  |
| `PLAY_MISSION_PASSED_TUNE` | 0153 | `value` |  |
| `PLAY_SOUND` | 0144 | `text value` |  |
| `POINT_CAMERA_AT_CHAR` | 012E | `value text text text value` |  |
| `POINT_CAMERA_AT_CHARS` | 012F | `value value text text text value` |  |
| `POINT_CAMERA_AT_POINT` | 01B0 | `value value value CAMERA_MOVE` |  |
| `PRINT` | 0146 | `key value value` |  |
| `PRINT_BIG` | 0147 | `key value value` |  |
| `PRINT_CARD` | 011E | `key value` |  |
| `PRINT_HELP` | 0241 | `key` |  |
| `PRINT_NOW` | 011D | `key value value` |  |
| `PRINT_WITH_NUMBER_BIG` | 0149 | `key value value value` |  |
| `PRINT_WITH_NUMBER_NOW` | 0148 | `key value value value` |  |
| `REGISTER_MISSION_GIVEN` | 0150 | nothing |  |
| `REGISTER_MISSION_PASSED` | 0151 | `key` |  |
| `RELEASE_WEATHER` | 0126 | nothing |  |
| `REMOVE_ALL_CHAR_WEAPONS` | 0242 | `value` |  |
| `REMOVE_ANIMATION` | 0243 | `text` |  |
| `REMOVE_BLIP` | 0122 | `value` |  |
| `REMOVE_CHAR_ELEGANTLY` | 018E | `value` |  |
| `REMOVE_IPL` | 0247 | `text` |  |
| `REMOVE_IPL_DISCREETLY` | 0248 | `text` |  |
| `REMOVE_PICKUP` | 0166 | `value` |  |
| `REQUEST_ANIMATION` | 024D | `text` | yes |
| `REQUEST_IPL` | 024F | `text` |  |
| `REQUEST_MODEL` | 015A | `text` |  |
| `RESTORE_CAMERA` | 0250 | nothing |  |
| `RESTORE_CAMERA_JUMPCUT` | 0129 | nothing |  |
| `SAVE_INT_TO_DEBUG_FILE` | 0251 | `value` |  |
| `SET_AREA_VISIBLE` | 0107 | `name` |  |
| `SET_BLIP_AS_FRIENDLY` | 0252 | `value value` |  |
| `SET_CAMERA_BEHIND_PLAYER` | 012A | nothing |  |
| `SET_CHAR_ACT` | 013E | `value text value` |  |
| `SET_CHAR_AS_PLAYER_FRIEND` | 0176 | `value value value` |  |
| `SET_CHAR_AT_MARK` | 0132 | `value text` |  |
| `SET_CHAR_COORDINATES` | 0173 | `value value value value` |  |
| `SET_CHAR_HEADING` | 0172 | `value value` |  |
| `SET_CHAR_HEAD_PITCH` | 013A | `value value` |  |
| `SET_CHAR_HEALTH` | 0269 | `value value` |  |
| `SET_CHAR_KINDA_STAY_IN_SAME_PLACE` | 026A | `value value` |  |
| `SET_CHAR_MOOD` | 013D | `value text value` |  |
| `SET_CHAR_NEVER_TARGETTED` | 026C | `value value` |  |
| `SET_CHAR_OBJ_GOTO_MARK` | 0133 | `value text value` |  |
| `SET_CHAR_OBJ_GOTO_PLAYER_ON_FOOT` | 0187 | `value value` |  |
| `SET_CHAR_OBJ_KILL_PLAYER_ANY_MEANS` | 0186 | `value value` |  |
| `SET_CHAR_OBJ_KILL_PLAYER_ON_FOOT` | 0185 | `value value` |  |
| `SET_CHAR_OBJ_NO_OBJ` | 0134 | `value` |  |
| `SET_CHAR_OBJ_RUN_TO_COORD` | 0188 | `value value value` |  |
| `SET_CHAR_ONLY_DAMAGED_BY_PLAYER` | 017A | `value value` |  |
| `SET_CHAR_PROOFS` | 017C | `value value value value value value` |  |
| `SET_CHAR_PROP` | 013F | `value text` |  |
| `SET_CHAR_RELATIONSHIP` | 026D | `value ACQUAINTANCE PEDTYPE` |  |
| `SET_CHAR_RUNNING` | 0180 | `value value` |  |
| `SET_CHAR_STAY_IN_SAME_PLACE` | 0181 | `value value` |  |
| `SET_CHAR_THREAT_SEARCH` | 0178 | `value THREAT` |  |
| `SET_CHAR_WAIT_STATE` | 018A | `value WAITSTATE value` |  |
| `SET_CUTSCENE_ANIM` | 0116 | `value text` |  |
| `SET_CUTSCENE_OFFSET` | 0113 | `value value value` |  |
| `SET_EVERYONE_IGNORE_PLAYER` | 0102 | `value value` |  |
| `SET_FADING_COLOUR` | 0164 | `value value value` |  |
| `SET_FIXED_CAMERA` | 012C | `text` |  |
| `SET_FIXED_CAMERA_POSITION` | 01AF | `value value value value value value` |  |
| `SET_GANG_WARS_ACTIVE` | 0277 | `value` |  |
| `SET_MAX_WANTED_LEVEL` | 014D | `value` |  |
| `SET_NEAR_CLIP` | 0114 | `value` |  |
| `SET_OBJECTIVE` | 011F | `key` |  |
| `SET_PED_DENSITY_MULTIPLIER` | 0162 | `value` |  |
| `SET_PLAYER_AS_LEADER` | 0182 | `value value` |  |
| `SET_PLAYER_CONTROL` | 0103 | `value value` |  |
| `SET_PLAYER_COORDINATES` | 0127 | `value value value value` |  |
| `SET_PLAYER_HEADING` | 0128 | `value value` |  |
| `SET_PLAYER_VISIBLE` | 0104 | `value value` |  |
| `SET_POLICE_IGNORE_PLAYER` | 014F | `value value` |  |
| `SET_RELATIONSHIP` | 028C | `ACQUAINTANCE PEDTYPE PEDTYPE` |  |
| `SET_SEQUENCE_TO_REPEAT` | 028F | `value value` |  |
| `SET_TIMER_BEEP_COUNTDOWN_TIME` | 0290 | `watch value` |  |
| `SET_TIME_OF_DAY` | 0124 | `value value` |  |
| `SET_TIME_SCALE` | 0291 | `value` |  |
| `SET_ZONE_GANG_STRENGTH` | 0298 | `text GANG value` |  |
| `SHAKE_CAM` | 01B1 | `value` |  |
| `SHUT_CHAR_UP` | 0299 | `value value` |  |
| `SIN` | 029A | `value out` |  |
| `SKIP_CUTSCENE_END` | 029B | nothing |  |
| `SKIP_CUTSCENE_START` | 029C | nothing |  |
| `SPIN_CHAR` | 013B | `value value` |  |
| `START_CUTSCENE` | 0117 | nothing |  |
| `START_MUSIC` | 0142 | `value` |  |
| `STOP_CHAR_TALKING` | 02D6 | `value` |  |
| `STOP_MUSIC` | 0143 | `value` |  |
| `SWITCH_STREAMING` | 0105 | `value` |  |
| `SWITCH_WIDESCREEN` | 01AE | `value` |  |
| `TASK_CHAT_WITH_CHAR` | 02B2 | `value value value value` |  |
| `TASK_DIE` | 02B3 | `value` |  |
| `TASK_DUCK` | 02B6 | `value value` |  |
| `TASK_FLEE_CHAR` | 02BA | `value value value value` |  |
| `TASK_FLEE_POINT` | 02BB | `value value value value value value` |  |
| `TASK_FOLLOW_PATH_NODES_TO_COORD` | 02BC | `value value value value PEDMOVE value` |  |
| `TASK_GO_STRAIGHT_TO_COORD` | 02BD | `value value value value PEDMOVE value` |  |
| `TASK_HANDS_UP` | 02BE | `value value` |  |
| `TASK_KILL_CHAR_ON_FOOT` | 02BF | `value value` |  |
| `TASK_KILL_CHAR_ON_FOOT_TIMED` | 02C0 | `value value value` |  |
| `TASK_PAUSE` | 02C2 | `value value` |  |
| `TASK_PLAY_ANIM` | 02C3 | `value text text value value value value value value` |  |
| `TASK_PLAY_ANIM_NON_INTERRUPTABLE` | 02C4 | `value text text value value value value value value` |  |
| `TASK_STAY_IN_SAME_PLACE` | 02C8 | `value value` |  |
| `TASK_TOGGLE_DUCK` | 02C9 | `value value` |  |
| `TASK_TURN_CHAR_TO_FACE_CHAR` | 02CA | `value value` |  |
| `TASK_USE_MOBILE_PHONE` | 02CB | `value value` |  |
| `TURN_CHAR_TO_FACE_CHAR` | 0138 | `value value` |  |
| `TURN_CHAR_TO_FACE_MARK` | 0137 | `value text` |  |
| `UNDRESS_CHAR` | 0157 | `value text` |  |
| `UNLOAD_SPECIAL_CHARACTER` | 010C | `value` |  |
| `WARP_CHAR_FROM_CAR_TO_COORD` | 019F | `value value value value` |  |
| `WAS_CUTSCENE_SKIPPED` | 02CF | nothing | yes |

## Known, but the game can't do it yet (236)

They compile, do nothing, and the log says so once.

| Command | Number | What's missing |
|---|---|---|
| `ADD_BLIP_FOR_CAR` | 01B8 | cars |
| `ADD_CHAR_DECISION_MAKER_EVENT_RESPONSE` | 01BA | decision tables |
| `ADD_MOVING_PARTICLE_EFFECT` | 01B3 | particle systems like that |
| `ADD_TO_CAR_ROTATION_VELOCITY` | 01BD | cars |
| `ARE_CREDITS_FINISHED` | 01BE | credits |
| `ATTACH_CHAR_TO_CAR` | 01BF | cars |
| `ATTACH_MISSION_AUDIO_TO_CHAR` | 01C0 | recorded lines |
| `AWARD_PLAYER_MISSION_RESPECT` | 01C1 | way to do that |
| `BREAK_OBJECT` | 01C2 | loose props a mission can place |
| `BURST_CAR_TYRE` | 01C3 | cars |
| `CAMERA_IS_VECTOR_MOVE_RUNNING` | 01C4 | that kind of camera |
| `CAMERA_IS_VECTOR_TRACK_RUNNING` | 01C5 | that kind of camera |
| `CAMERA_PERSIST_POS` | 01C6 | that kind of camera |
| `CAMERA_PERSIST_TRACK` | 01C7 | that kind of camera |
| `CAMERA_RESET_NEW_SCRIPTABLES` | 01C8 | that kind of camera |
| `CAMERA_SET_VECTOR_MOVE` | 01C9 | that kind of camera |
| `CAMERA_SET_VECTOR_TRACK` | 01CA | that kind of camera |
| `CHANGE_CAR_COLOUR` | 01CC | cars |
| `CLEAR_ALL_SCRIPT_ROADBLOCKS` | 01A3 | roadblocks a mission can put up |
| `CLEAR_AREA_OF_CARS` | 01CD | cars |
| `CLEAR_CHAR_DECISION_MAKER_EVENT_RESPONSE` | 01CE | decision tables |
| `CLEAR_EXTRA_COLOURS` | 0101 | way to do that |
| `CLEAR_MISSION_AUDIO` | 015F | recorded lines |
| `CLEAR_SKIP` | 01D5 | way to do that |
| `CLOSE_GARAGE` | 0195 | garages |
| `CONTROL_MOVABLE_VEHICLE_PART` | 01D7 | cars |
| `COPY_CHAR_DECISION_MAKER` | 01D8 | decision tables |
| `CREATE_CAR` | 0199 | cars |
| `CREATE_CHAR_AS_PASSENGER` | 01DA | way to do that |
| `CREATE_CHAR_INSIDE_CAR` | 01DB | cars |
| `CREATE_CLOTHES_PICKUP` | 0167 | clothes on the ground |
| `CREATE_FX_SYSTEM` | 01DC | particle systems like that |
| `CREATE_FX_SYSTEM_ON_CAR` | 01DD | cars |
| `CREATE_FX_SYSTEM_ON_CAR_WITH_DIRECTION` | 01DE | cars |
| `CREATE_FX_SYSTEM_ON_CHAR` | 01DF | particle systems like that |
| `CREATE_GROUP` | 01E0 | groups with their own leader |
| `CREATE_MISSION_TRAIN` | 01E1 | trains |
| `CREATE_OBJECT` | 0190 | loose props a mission can place |
| `CREATE_OBJECT_NO_OFFSET` | 01E2 | loose props a mission can place |
| `CREATE_PROTECTION_PICKUP` | 0168 | vests on the ground |
| `CREATE_SCRIPT_ROADBLOCK` | 01A2 | roadblocks a mission can put up |
| `CUSTOM_PLATE_FOR_NEXT_CAR` | 01E5 | cars |
| `DAMAGE_CAR_DOOR` | 01E6 | cars |
| `DAMAGE_CAR_PANEL` | 01E7 | cars |
| `DELETE_ALL_TRAINS` | 01E8 | trains |
| `DELETE_CAR` | 01E9 | cars |
| `DELETE_OBJECT` | 0191 | loose props a mission can place |
| `DETACH_CHAR_FROM_CAR` | 01EA | cars |
| `DISABLE_ALL_ENTRY_EXITS` | 01EB | doors a mission can shut |
| `DOES_OBJECT_EXIST` | 01F1 | loose props a mission can place |
| `DONT_REMOVE_OBJECT` | 01F2 | loose props a mission can place |
| `EXPLODE_CAR` | 01F4 | cars |
| `EXTEND_ROUTE` | 01F5 | cars |
| `FLUSH_ROUTE` | 01F6 | cars |
| `FORCE_CAR_LIGHTS` | 01F7 | cars |
| `FREEZE_CAR_POSITION` | 01F8 | cars |
| `FREEZE_OBJECT_POSITION` | 01FA | loose props a mission can place |
| `GET_BEAT_TRACK_STATUS` | 01FE | rhythm games |
| `GET_CAR_COORDINATES` | 01FF | cars |
| `GET_CAR_HEADING` | 0200 | cars |
| `GET_CAR_HEALTH` | 0201 | cars |
| `GET_CAR_SPEED` | 01A1 | cars |
| `GET_CHAR_ANIM_CURRENT_TIME` | 0202 | recorded moves |
| `GET_CHAR_AREA_VISIBLE` | 0203 | way to do that |
| `GET_CURRENT_CHAR_WEAPON` | 0206 | way to do that |
| `GET_DOOR_ANGLE_RATIO` | 0208 | cars |
| `GET_DRIVER_OF_CAR` | 0209 | cars |
| `GET_OFFSET_FROM_CAR_IN_WORLD_COORDS` | 020A | cars |
| `HAS_CAR_BEEN_DAMAGED_BY_CHAR` | 020D | cars |
| `HAS_CAR_RECORDING_BEEN_LOADED` | 020E | cars |
| `HAS_MISSION_AUDIO_FINISHED` | 015E | recorded lines |
| `HAS_MISSION_AUDIO_LOADED` | 015C | recorded lines |
| `HAS_OBJECT_OF_TYPE_BEEN_SMASHED` | 0212 | loose props a mission can place |
| `IS_BUTTON_PRESSED` | 0214 | buttons a script can read |
| `IS_CAR_DEAD` | 0215 | cars |
| `IS_CAR_HEALTH_GREATER` | 0216 | cars |
| `IS_CHAR_IN_ANY_CAR` | 019C | cars |
| `IS_CHAR_IN_CAR` | 0218 | cars |
| `IS_CHAR_SHOOTING` | 021B | way to do that |
| `IS_CHAR_SHOOTING_IN_AREA` | 021C | way to do that |
| `IS_CHAR_SITTING_IN_ANY_CAR` | 021D | cars |
| `IS_CHAR_SITTING_IN_CAR` | 021E | cars |
| `IS_CLOSEST_OBJECT_OF_TYPE_SMASHED_OR_DAMAGED` | 0221 | loose props a mission can place |
| `IS_GARAGE_CLOSED` | 0197 | garages |
| `IS_GARAGE_OPEN` | 0196 | garages |
| `IS_PLAYBACK_GOING_ON_FOR_CAR` | 0222 | cars |
| `IS_PLAYER_IN_ANY_CAR` | 019D | cars |
| `IS_PLAYER_ON_ANY_BIKE` | 019E | cars |
| `IS_PLAYER_TARGETTING_CHAR` | 0224 | way to do that |
| `KILL_FX_SYSTEM` | 0226 | particle systems like that |
| `LOAD_CHAR_DECISION_MAKER` | 0227 | decision tables |
| `LOAD_MISSION_AUDIO` | 015B | recorded lines |
| `LOCATE_CAR_2D` | 0229 | cars |
| `LOCATE_CAR_3D` | 022A | cars |
| `LOCATE_CHAR_ANY_MEANS_CAR_2D` | 022D | cars |
| `LOCATE_CHAR_IN_CAR_2D` | 0230 | cars |
| `LOCK_CAR_DOORS` | 019A | cars |
| `MAKE_OBJECT_TARGETTABLE` | 0232 | loose props a mission can place |
| `MARK_CAR_AS_NO_LONGER_NEEDED` | 0234 | cars |
| `MARK_MISSION_TRAINS_AS_NO_LONGER_NEEDED` | 0235 | trains |
| `MARK_OBJECT_AS_NO_LONGER_NEEDED` | 0236 | loose props a mission can place |
| `NO_SPECIAL_CAMERA_FOR_THIS_GARAGE` | 0198 | garages |
| `OPEN_CAR_DOOR` | 0237 | cars |
| `OPEN_GARAGE` | 0194 | garages |
| `PAUSE_PLAYBACK_RECORDED_CAR` | 0239 | cars |
| `PLAYER_TAKE_OFF_GOGGLES` | 023B | goggles |
| `PLAY_AND_KILL_FX_SYSTEM` | 023C | particle systems like that |
| `PLAY_BEAT_TRACK` | 023D | rhythm games |
| `PLAY_FX_SYSTEM` | 023E | particle systems like that |
| `PLAY_MISSION_AUDIO` | 015D | recorded lines |
| `POP_CAR_DOOR` | 023F | cars |
| `PRELOAD_BEAT_TRACK` | 0240 | rhythm games |
| `REMOVE_ALL_SCRIPT_FIRES` | 01B6 | fires a mission can light |
| `REMOVE_CAR_RECORDING` | 0244 | cars |
| `REMOVE_DECISION_MAKER` | 0245 | decision tables |
| `REMOVE_GROUP` | 0246 | groups with their own leader |
| `REMOVE_PARTICLE_EFFECTS_IN_AREA` | 01B4 | particle systems like that |
| `REMOVE_SCRIPT_FIRE` | 0249 | fires a mission can light |
| `REMOVE_WEAPON_FROM_CHAR` | 024A | way to do that |
| `REPORT_MISSION_AUDIO_EVENT_AT_OBJECT` | 024B | loose props a mission can place |
| `REPORT_MISSION_AUDIO_EVENT_AT_POSITION` | 024C | recorded lines |
| `REQUEST_CAR_RECORDING` | 024E | cars |
| `SET_BLIP_ENTRY_EXIT` | 0253 | doors a mission can shut |
| `SET_CAN_BURST_CAR_TYRES` | 0254 | cars |
| `SET_CAR_CAN_BE_VISIBLY_DAMAGED` | 0255 | cars |
| `SET_CAR_COORDINATES` | 0256 | cars |
| `SET_CAR_DENSITY_MULTIPLIER` | 0163 | cars |
| `SET_CAR_FORWARD_SPEED` | 0257 | cars |
| `SET_CAR_HEADING` | 0258 | cars |
| `SET_CAR_HEALTH` | 0259 | cars |
| `SET_CAR_HEAVY` | 025A | cars |
| `SET_CAR_ONLY_DAMAGED_BY_PLAYER` | 025B | cars |
| `SET_CAR_PROOFS` | 025C | cars |
| `SET_CAR_ROTATION_VELOCITY` | 025D | cars |
| `SET_CAR_STRONG` | 025E | cars |
| `SET_CAR_VISIBLE` | 025F | cars |
| `SET_CHAR_ACCURACY` | 017F | way to do that |
| `SET_CHAR_ALLOWED_TO_DUCK` | 0260 | way to do that |
| `SET_CHAR_ANIM_SPEED` | 0261 | recorded moves |
| `SET_CHAR_AREA_VISIBLE` | 0262 | way to do that |
| `SET_CHAR_BLEEDING` | 0263 | way to do that |
| `SET_CHAR_BULLETPROOF_VEST` | 0264 | way to do that |
| `SET_CHAR_CANT_BE_DRAGGED_OUT` | 017D | cars |
| `SET_CHAR_CAN_BE_DAMAGED_BY_MEMBERS_OF_GANG` | 017B | way to do that |
| `SET_CHAR_COLLISION` | 0265 | way to do that |
| `SET_CHAR_DECISION_MAKER` | 0266 | decision tables |
| `SET_CHAR_GET_OUT_UPSIDE_DOWN_CAR` | 0267 | cars |
| `SET_CHAR_HAS_USED_ENTRY_EXIT` | 0268 | doors a mission can shut |
| `SET_CHAR_MAX_HEALTH` | 026B | way to do that |
| `SET_CHAR_OBJ_LEAVE_ANY_CAR` | 0189 | cars |
| `SET_CHAR_PERSONALITY` | 0179 | way to do that |
| `SET_CHAR_SHOOT_RATE` | 026E | way to do that |
| `SET_CHAR_STAY_IN_CAR_WHEN_JACKED` | 026F | cars |
| `SET_CHAR_SUFFERS_CRITICAL_HITS` | 0270 | way to do that |
| `SET_CHAR_USES_UPPERBODY_DAMAGE_ANIMS_ONLY` | 0271 | recorded moves |
| `SET_CHAR_WEAPON_SKILL` | 0272 | way to do that |
| `SET_CREATE_RANDOM_GANG_MEMBERS` | 0273 | way to do that |
| `SET_CURRENT_CHAR_WEAPON` | 0274 | way to do that |
| `SET_DARKNESS_EFFECT` | 0275 | way to do that |
| `SET_EXTRA_COLOURS` | 0100 | way to do that |
| `SET_FOLLOW_NODE_THRESHOLD_DISTANCE` | 0276 | way to do that |
| `SET_GROUP_LEADER` | 0278 | groups with their own leader |
| `SET_GROUP_MEMBER` | 0279 | groups with their own leader |
| `SET_HEADING_FOR_ATTACHED_PLAYER` | 027A | way to do that |
| `SET_HEATHAZE_EFFECT` | 027B | way to do that |
| `SET_INFRARED_VISION` | 027C | goggles |
| `SET_INTERPOLATION_PARAMETERS` | 027D | way to do that |
| `SET_INT_STAT` | 027E | way to do that |
| `SET_MAX_FIRE_GENERATIONS` | 027F | fires a mission can light |
| `SET_MISSION_AUDIO_POSITION` | 0280 | recorded lines |
| `SET_MUSIC_DOES_FADE` | 0281 | way to do that |
| `SET_NIGHT_VISION` | 0282 | goggles |
| `SET_OBJECT_COLLISION` | 0192 | loose props a mission can place |
| `SET_OBJECT_COLLISION_DAMAGE_EFFECT` | 0283 | loose props a mission can place |
| `SET_OBJECT_DYNAMIC` | 0193 | loose props a mission can place |
| `SET_OBJECT_HEADING` | 0284 | loose props a mission can place |
| `SET_OBJECT_HEALTH` | 0285 | loose props a mission can place |
| `SET_OBJECT_ONLY_DAMAGED_BY_PLAYER` | 0286 | loose props a mission can place |
| `SET_OBJECT_ROTATION` | 0287 | loose props a mission can place |
| `SET_PLAYBACK_SPEED` | 0288 | way to do that |
| `SET_PLAYER_ENTER_CAR_BUTTON` | 0289 | cars |
| `SET_PLAYER_GROUP_RECRUITMENT` | 028A | groups with their own leader |
| `SET_PLAYER_MOOD` | 0165 | way to do that |
| `SET_RAILTRACK_RESISTANCE_MULT` | 028B | trains |
| `SET_SCRIPT_LIMIT_TO_GANG_SIZE` | 028D | way to do that |
| `SET_SENSE_RANGE` | 028E | way to do that |
| `SET_SHORTCUT_DROPOFF_POINT_FOR_MISSION` | 0154 | fast travel |
| `SET_TRAIN_CRUISE_SPEED` | 0292 | trains |
| `SET_TRAIN_SPEED` | 0293 | trains |
| `SET_UP_SKIP` | 0294 | way to do that |
| `SET_VEHICLE_AREA_VISIBLE` | 0295 | cars |
| `SET_VEHICLE_IS_CONSIDERED_BY_PLAYER` | 0296 | cars |
| `SET_VISIBILITY_OF_CLOSEST_OBJECT_OF_TYPE` | 0108 | loose props a mission can place |
| `SET_WANTED_MULTIPLIER` | 0297 | way to do that |
| `SET_ZONE_CAR_INFO` | 016A | cars |
| `SET_ZONE_CIVILIAN_CAR_INFO` | 016B | cars |
| `SET_ZONE_GROUP` | 016C | crowds by district |
| `SET_ZONE_PED_INFO` | 0169 | crowds by district |
| `SLIDE_OBJECT` | 029D | loose props a mission can place |
| `START_CHAR_FACIAL_TALK` | 029E | way to do that |
| `START_CREDITS` | 029F | credits |
| `START_PLAYBACK_RECORDED_CAR` | 02A0 | cars |
| `START_SCRIPT_FIRE` | 01B5 | fires a mission can light |
| `STOP_BEAT_TRACK` | 02A1 | rhythm games |
| `STOP_CHAR_FACIAL_TALK` | 02A2 | way to do that |
| `STOP_CREDITS` | 02A3 | credits |
| `STOP_PLAYBACK_RECORDED_CAR` | 02A4 | cars |
| `STORE_CAR_CHAR_IS_IN_NO_SAVE` | 02A5 | cars |
| `STORE_CAR_PLAYER_IS_IN` | 01A0 | cars |
| `SUPPRESS_CAR_MODEL` | 02A6 | cars |
| `SWAP_NEAREST_BUILDING_MODEL` | 01B7 | way to do that |
| `SWITCH_CAR_SIREN` | 02A7 | cars |
| `SWITCH_EMERGENCY_SERVICES` | 02A8 | way to do that |
| `SWITCH_PED_ROADS_OFF` | 02A9 | cars |
| `SWITCH_PED_ROADS_ON` | 02AA | cars |
| `SWITCH_RANDOM_TRAINS` | 02AB | trains |
| `SWITCH_ROADS_OFF` | 02AC | cars |
| `SWITCH_ROADS_ON` | 02AD | cars |
| `SWITCH_RUBBISH` | 0106 | loose trash a script can switch |
| `TASK_AIM_GUN_AT_COORD` | 02AE | way to do that |
| `TASK_CAR_DRIVE_TO_COORD` | 02AF | cars |
| `TASK_CAR_TEMP_ACTION` | 02B0 | cars |
| `TASK_CHAR_SLIDE_TO_COORD_AND_PLAY_ANIM` | 02B1 | recorded moves |
| `TASK_DRIVE_BY` | 02B4 | cars |
| `TASK_DRIVE_POINT_ROUTE_ADVANCED` | 02B5 | cars |
| `TASK_ENTER_CAR_AS_DRIVER` | 02B7 | cars |
| `TASK_ENTER_CAR_AS_PASSENGER` | 02B8 | cars |
| `TASK_EVERYONE_LEAVE_CAR` | 02B9 | cars |
| `TASK_LEAVE_ANY_CAR` | 02C1 | cars |
| `TASK_SHOOT_AT_COORD` | 02C5 | way to do that |
| `TASK_SHUFFLE_TO_NEXT_CAR_SEAT` | 02C6 | cars |
| `TASK_SIT_DOWN` | 02C7 | way to do that |
| `UNLOCK_ALL_CAR_DOORS_IN_AREA` | 019B | cars |
| `UNPAUSE_PLAYBACK_RECORDED_CAR` | 02CC | cars |
| `WARP_CHAR_INTO_CAR` | 02CD | cars |
| `WARP_CHAR_INTO_CAR_AS_PASSENGER` | 02CE | cars |
