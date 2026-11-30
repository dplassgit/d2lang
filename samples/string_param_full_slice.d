s = '123456'

f: proc(r: range) {print s[r]}
f(0: length(s))
