a=1

procTest: proc {
  if a == 1 {
    println a
    return
  } else {
    println 4
    return
  }
}

procTest()
