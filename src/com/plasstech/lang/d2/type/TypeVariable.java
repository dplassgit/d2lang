package com.plasstech.lang.d2.type;

import java.util.Objects;

/** Represents a generic type parameter (e.g. "T" or "U") occupying 8 bytes. */
public class TypeVariable extends SimpleType {
  public TypeVariable(String name) {
    super(name, 8);
  }

  @Override
  public boolean isTypeVariable() {
    return true;
  }

  @Override
  public int hashCode() {
    return Objects.hash(TypeVariable.class.getName(), name(), size());
  }
}
