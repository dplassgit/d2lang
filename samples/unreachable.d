unreachable: proc(n: int): bool {
  return true
  if n == 3 { return false }
  return true
}

println unreachable(1)
println unreachable(3)
