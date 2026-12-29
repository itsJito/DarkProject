# main.ask, byte by byte

Little-endian all the way through. `word` is a 16-bit length and that many bytes of UTF-8.

| Part | What's in it |
|---|---|
| `ASK2` | 4 bytes |
| sum | 32 bits, CRC-32 of everything after it |
| counts | 16 bits each: variables, texts, labels, files, the most variables of its own any script has. 32 bits each: line entries, bytes of code |
| variables, texts | a word each. A row of variables is `name[0]`, `name[1]` and so on, next to each other |
| labels | 32-bit offset into the code, 8 bits (1: a mission starts here), a word |
| files | a word each |
| lines | 32-bit offset, 16-bit file, 32-bit line. For naming the line when something goes wrong |
| code | the rest |

A command is a 16-bit number, what comes with it, and a 0 byte. `8000` on the number means "not".
Below `0100` SERVELLO does it (`opcodes.json`), from `0100` up it's the game's, in the game's own table.

| Kind | Then |
|---|---|
| 1 | a 32-bit whole number |
| 2 | a 32-bit float |
| 3 | 16 bits, which shared variable |
| 4 | 16 bits, which text |
| 5 | 32 bits, an offset into the code. That's all that's left of a label |
| 6 | 16 bits, which of its own variables. 0 is TIMERA, 1 is TIMERB |
| 7 | like 3, but the command fills it in |
| 8 | like 6, but the command fills it in |
| 9 | one out of a row: 8 bits (1: the row's its own, 2: so is the one that counts, 4: the command fills it in), then 16 bits each: the first of the row, the variable that says which, how many there are |

16 of those at the most. Change anything in here and both SERVELLOs, KMPYLR and `test.py` change with it.
