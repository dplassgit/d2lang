package com.plasstech.lang.d2.type;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.Test;

public class RecordReferenceTypeTest {
  private static final ImmutableMap<String, VarType> BINDING =
      ImmutableMap.of("S", VarType.STRING, "T", VarType.INT);
  private static final ImmutableList<TypeVariable> FORMALS =
      ImmutableList.of(new TypeVariable("T"), new TypeVariable("S"));

  private static final RecordReferenceType SIMPLE_RECORD = new RecordReferenceType("simple");
  private static final RecordReferenceType UNBOUND_RECORD =
      new RecordReferenceType("simple", FORMALS);
  private static final RecordReferenceType BOUND_RECORD =
      new RecordReferenceType("simple", ImmutableList.of(VarType.INT));

  @Test
  public void simple() {
    assertThat(SIMPLE_RECORD.typeArguments()).isEmpty();
    assertThat(SIMPLE_RECORD.isGeneric()).isFalse();
    assertThat(SIMPLE_RECORD.isBound()).isFalse();
  }

  @Test
  public void unbound() {
    assertThat(UNBOUND_RECORD.typeArguments()).isEqualTo(FORMALS);
    assertThat(UNBOUND_RECORD.isGeneric()).isTrue();
    assertThat(UNBOUND_RECORD.isBound()).isFalse();
  }

  @Test
  public void bound() {
    assertThat(BOUND_RECORD.typeArguments()).containsExactly(VarType.INT);
    assertThat(BOUND_RECORD.isGeneric()).isTrue();
    assertThat(BOUND_RECORD.isBound()).isTrue();
  }

  @Test
  public void bind_nongeneric() {
    assertThrows(
        IllegalStateException.class,
        () -> {
          SIMPLE_RECORD.bind(BINDING);
        });
  }

  @Test
  public void bind_bound() {
    assertThrows(
        IllegalStateException.class,
        () -> {
          BOUND_RECORD.bind(BINDING);
        });
  }

  @Test
  public void bind_wrongCount() {
    assertThrows(
        IllegalStateException.class,
        () -> {
          UNBOUND_RECORD.bind(ImmutableMap.of());
        });
  }

  @Test
  public void bind_unbound() {
    RecordReferenceType newBound = UNBOUND_RECORD.bind(BINDING);
    assertThat(newBound.typeArguments()).containsExactly(VarType.INT, VarType.STRING);
    assertThat(newBound.isBound()).isTrue();
  }
}
