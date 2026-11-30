fun: proc(a: int, b: int, c: int, d: int) {
  c = ((a + b) * ((a * b) * ((a - b) * ((a + c) * ((a * c) * ((a - c) *
      ((a + d) * ((a * d) * ((a - d) * ((b + c) * ((b * c) * ((b - c) *
      ((b + d) * (b * d))))))))))))))
  println c
}
fun(1, 2, 3, 4)
