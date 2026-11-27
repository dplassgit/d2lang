package com.plasstech.lang.d2.type;

import com.google.common.base.Joiner;
import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** A forward (or backward) reference to a record type. */
public class RecordReferenceType extends PointerType {
  private final ImmutableList<VarType> typeArguments;
  private final String baseName;
  private final String fqName;

  public static String toFqName(String recordName, List<? extends VarType> typeArguments) {
    if (typeArguments.size() > 0) {
      return String.format(
          "%s<%s>",
          recordName, Joiner.on(", ").join(typeArguments.stream().map(VarType::toString).toList()));
    } else {
      return recordName;
    }
  }

  /**
   * @param baseName the base name
   */
  public RecordReferenceType(String baseName) {
    this(baseName, ImmutableList.of());
  }

  /**
   * @param baseName the base name
   * @param typeArguments the type arguments
   */
  public RecordReferenceType(String baseName, List<? extends VarType> typeArguments) {
    super(baseName);
    this.typeArguments = ImmutableList.copyOf(typeArguments);
    this.fqName = toFqName(baseName, typeArguments);
    this.baseName = baseName;
  }

  @Deprecated
  public RecordReferenceType(
      String baseName, List<? extends VarType> formalTypes, List<VarType> actualTypes) {
    this(baseName, !actualTypes.isEmpty() ? actualTypes : formalTypes);
  }

  public String fqName() {
    return fqName;
  }

  public String baseName() {
    return baseName;
  }

  @Override
  public final boolean isRecord() {
    return true;
  }

  @Override
  public final boolean compatibleWith(VarType that) {
    return that.equals(this) || that.isNull();
  }

  @Override
  public String toString() {
    return String.format("RECORD %s", fqName());
  }

  @Override
  public boolean equals(Object obj) {
    if (obj == null || !(obj instanceof RecordReferenceType)) {
      return false;
    }
    return this.hashCode() == obj.hashCode();
  }

  @Override
  public int hashCode() {
    return Objects.hash(name(), typeArguments(), size()) + 7;
  }

  public ImmutableList<VarType> typeArguments() {
    return typeArguments;
  }

  /** Alias for typeArguments during migration. */
  public ImmutableList<VarType> actualTypes() {
    return typeArguments;
  }

  public boolean isGeneric() {
    return !typeArguments.isEmpty();
  }

  public boolean isBound() {
    return isGeneric() && typeArguments.stream().noneMatch(VarType::isTypeVariable);
  }

  public RecordReferenceType bind(Map<String, VarType> mapping) {
    Preconditions.checkState(
        !isBound(), "Cannot re-bind an already bound RECORD %s", toString());
    Preconditions.checkState(
        isGeneric(), "Cannot bind a non-generic RECORD %s", toString());
    Preconditions.checkState(
        mapping.size() == typeArguments.size(),
        "Wrong number of actual type parameters to RECORD %s; expected %s, saw %s",
        toString(),
        typeArguments.size(),
        mapping.size());
    List<VarType> actuals =
        typeArguments.stream()
            .map(
                arg -> {
                  if (arg.isTypeVariable()) {
                    VarType mapped = mapping.get(arg.name());
                    if (mapped == null) {
                      throw new IllegalStateException("Could not find type variable " + arg.name());
                    }
                    return mapped;
                  }
                  return arg;
                })
            .toList();
    return new RecordReferenceType(baseName(), actuals);
  }
}
