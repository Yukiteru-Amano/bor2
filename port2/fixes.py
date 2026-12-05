# Точечные правки кода под новый Minecraft. Сохраняет число строк (номера строк в ошибках остаются верными).
import json, os, re, sys

JV = 'src/main/java'
data = json.load(open('fixdata.json')) if os.path.exists('fixdata.json') else {}

def read(p):
    return open(p, encoding='utf-8').read()

def write(p, s):
    open(p, 'w', encoding='utf-8').write(s)

def find_close(s, i):
    """i указывает на '(' ; вернуть индекс парной ')'."""
    depth = 0
    j = i
    instr = None
    while j < len(s):
        c = s[j]
        if instr:
            if c == '\\':
                j += 2
                continue
            if c == instr:
                instr = None
        elif c in '"\'':
            instr = c
        elif c == '(':
            depth += 1
        elif c == ')':
            depth -= 1
            if depth == 0:
                return j
        j += 1
    return -1

def split_args(a):
    out, depth, cur, instr = [], 0, '', None
    i = 0
    while i < len(a):
        c = a[i]
        if instr:
            cur += c
            if c == '\\':
                cur += a[i + 1]; i += 1
            elif c == instr:
                instr = None
        elif c in '"\'':
            instr = c; cur += c
        elif c in '([{<' and c != '<':
            depth += 1; cur += c
        elif c in ')]}':
            depth -= 1; cur += c
        elif c == ',' and depth == 0:
            out.append(cur.strip()); cur = ''
        else:
            cur += c
        i += 1
    if cur.strip():
        out.append(cur.strip())
    return out

OR = {  # метод -> (новое имя, значение по умолчанию | None)
    'getInt': ('getIntOr', '0'), 'getLong': ('getLongOr', '0L'), 'getBoolean': ('getBooleanOr', 'false'),
    'getFloat': ('getFloatOr', '0f'), 'getDouble': ('getDoubleOr', '0.0'), 'getString': ('getStringOr', '""'),
    'getShort': ('getShortOr', '(short) 0'), 'getByte': ('getByteOr', '(byte) 0'),
}
ARR = {'getIntArray': 'new int[0]', 'getLongArray': 'new long[0]', 'getByteArray': 'new byte[0]'}
PAT = re.compile(r'\.(getInt|getLong|getBoolean|getFloat|getDouble|getString|getShort|getByte|getCompound|getList|getIntArray|getLongArray|getByteArray)\(')

def fix_line(line):
    pos = 0
    res = ''
    while True:
        m = PAT.search(line, pos)
        if not m:
            return res + line[pos:]
        op = m.end() - 1
        cl = find_close(line, op)
        if cl < 0:
            return res + line[pos:]
        name = m.group(1)
        args = split_args(line[op + 1:cl])
        inner = fix_line(','.join(args)) if False else None
        args = [fix_line(a) for a in args]
        if name in OR and len(args) == 1:
            new = '.%s(%s, %s)' % (OR[name][0], args[0], OR[name][1])
        elif name == 'getCompound' and len(args) == 1:
            new = '.getCompoundOrEmpty(%s)' % args[0]
        elif name == 'getList' and len(args) >= 1:
            new = '.getListOrEmpty(%s)' % args[0]
        elif name in ARR and len(args) == 1:
            new = '.%s(%s).orElse(%s)' % (name, args[0], ARR[name])
        else:
            new = line[m.start():cl + 1]
        res += line[pos:m.start()] + new
        pos = cl + 1

def apply_optional():
    n = 0
    for rel, lines in data.get('optional', {}).items():
        p = os.path.join(JV, rel)
        if not os.path.exists(p):
            continue
        src = read(p).split('\n')
        for ln in lines:
            if 1 <= ln <= len(src):
                new = fix_line(src[ln - 1])
                if new != src[ln - 1]:
                    src[ln - 1] = new
                    n += 1
        write(p, '\n'.join(src))
    print('optional fixes:', n)

if __name__ == '__main__':
    apply_optional()
