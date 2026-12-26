"""IntelData and Bloom out of Intel.kt, without the Android parts of that file."""
import re, sys
t = open(sys.argv[1], encoding="utf-8").read()
a, b = t.index("class Bloom"), t.index("\nobject Intel")
head = re.sub(r"import android.*\n", "", t[t.index("package"):a]); body = t[a:b]
if body.rstrip().endswith("*/"): body = body[:body.rindex("/**")]
open(sys.argv[2], "w", encoding="utf-8").write(head + body)
