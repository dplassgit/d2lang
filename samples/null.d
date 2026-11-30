r: record {i: int}

a: r
a=new r
a.i = 3

println a == null
println a.i

a = null
println a == null
