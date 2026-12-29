# AstrattoSkript in one page

The whole story is in `Astratto/docs/ASTRATTOSKRIPT.md`. Every command is in `COMMANDS.md`. How a script should look is in the six `AstrattoSkriptExample` files.

```
MISSION_START                      // the game knows it by its SCRIPT_NAME
SCRIPT_NAME coffee
GOSUB mission_start_coffee
IF HAS_DEATHARREST_BEEN_EXECUTED   // died or got booked: straight to here
	GOSUB mission_failed_coffee
ENDIF
GOSUB mission_cleanup_coffee       // always runs
MISSION_END
```

| | |
|---|---|
| Shared, saved | `VAR_INT` `VAR_FLOAT` `VAR_TEXT_LABEL $line` |
| Only this script, between `{` and `}` | `LVAR_INT` `LVAR_FLOAT` `LVAR_TEXT_LABEL` |
| A row of them | `VAR_INT guard[8]`, `guard[i]` |
| Sums, one a line | `a = 5`, `a ++`, `a += 2`, `a = b * c`, `x +=@ 0.5` (a second), `x =# a` (whole to decimal) |
| Questions | `IF` / `WHILE`, up to 8 with `AND` or `OR`, `NOT` in front, `= < > <= >=` |
| Loops | `WHILE` `ENDWHILE`, `REPEAT 8 i` `ENDREPEAT`, `BREAK` |
| Choices | `SWITCH` `CASE` `DEFAULT` `BREAK` `ENDSWITCH` |
| Places | `label:`, `GOTO`, `GOSUB` and `RETURN`, `START_NEW_SCRIPT label` |
| Clocks | `TIMERA`, `TIMERB`, `WAIT 1000` is a second |

- Every loop needs a `WAIT 0`.
- X Y Z has Z up. Z -100.0 is on the ground. Headings are degrees, times are thousandths of a second.
- What people say is in `missions/text`, a `[KEY]` and the line under it.
- Capitals don't matter.
