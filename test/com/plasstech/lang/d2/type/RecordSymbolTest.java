package com.plasstech.lang.d2.type;

import static com.google.common.truth.Truth.assertThat;

import org.junit.Test;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.plasstech.lang.d2.parse.node.ArrayDeclarationNode;
import com.plasstech.lang.d2.parse.node.ConstNode;
import com.plasstech.lang.d2.parse.node.DeclarationNode;
import com.plasstech.lang.d2.parse.node.RecordDeclarationNode;

public class RecordSymbolTest {

  @Test
  public void isGeneric_noFormals() {
    RecordDeclarationNode node = new RecordDeclarationNode("rec", ImmutableList.of(), null);
    RecordSymbol rs = new RecordSymbol(node);
    assertThat(rs.isGeneric()).isFalse();
    assertThat(rs.varType()).isNotNull();
  }

  @Test
  public void isGeneric_formals() {
    RecordDeclarationNode node =
        new RecordDeclarationNode("rec", ImmutableList.of(), null, ImmutableList.of("T"));
    RecordSymbol rs = new RecordSymbol(node);
    assertThat(rs.isGeneric()).isTrue();
    assertThat(rs.varType()).isNotNull();
  }

  @Test
  public void name_unbound() {
    RecordDeclarationNode node =
        new RecordDeclarationNode("rec", ImmutableList.of(), null, ImmutableList.of("T", "U"));
    RecordSymbol unboundSymbol = new RecordSymbol(node);
    assertThat(unboundSymbol.name()).isEqualTo("rec<T: unbound, U: unbound>");
    assertThat(unboundSymbol.varType()).isNotNull();
  }

  @Test
  public void bind_name_noFields() {
    RecordDeclarationNode node =
        new RecordDeclarationNode("rec", ImmutableList.of(), null, ImmutableList.of("T", "U"));
    RecordSymbol unboundSymbol = new RecordSymbol(node);
    assertThat(unboundSymbol.varType()).isNotNull();

    RecordSymbol boundSymbol =
        unboundSymbol.bind(ImmutableMap.of("U", VarType.STRING, "T", VarType.INT));
    assertThat(boundSymbol.name()).isEqualTo("rec<INT, STRING>");
    assertThat(boundSymbol.varType()).isNotNull();
  }

  @Test
  public void bind_noGenericFields() {
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(new DeclarationNode("f1", VarType.INT, null)),
            null,
            ImmutableList.of("T", "U"));
    RecordSymbol unboundSymbol = new RecordSymbol(node);
    assertThat(unboundSymbol.fieldType("f1")).isEqualTo(VarType.INT);
    assertThat(unboundSymbol.varType()).isNotNull();

    RecordSymbol boundSymbol =
        unboundSymbol.bind(ImmutableMap.of("U", VarType.STRING, "T", VarType.INT));
    assertThat(boundSymbol.name()).isEqualTo("rec<INT, STRING>");
    assertThat(boundSymbol.varType()).isNotNull();
  }

  @Test
  public void bind_genericField() {
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(new DeclarationNode("f1", new TypeVariable("T"), null)),
            null,
            ImmutableList.of("T"));
    RecordSymbol unboundSymbol = new RecordSymbol(node);
    assertThat(unboundSymbol.fieldType("f1")).isInstanceOf(TypeVariable.class);
    assertThat(unboundSymbol.varType()).isNotNull();

    RecordSymbol boundSymbol = unboundSymbol.bind(ImmutableMap.of("T", VarType.STRING));
    assertThat(boundSymbol.name()).isEqualTo("rec<STRING>");
    assertThat(boundSymbol.fieldType("f1")).isEqualTo(VarType.STRING);
    assertThat(boundSymbol.varType()).isNotNull();
  }

  @Test
  public void bind_repeatedGenericField() {
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", new TypeVariable("T"), null),
                new DeclarationNode("f2", new TypeVariable("T"), null)),
            null,
            ImmutableList.of("T"));
    RecordSymbol unboundSymbol = new RecordSymbol(node);
    assertThat(unboundSymbol.varType()).isNotNull();

    RecordSymbol boundSymbol = unboundSymbol.bind(ImmutableMap.of("T", VarType.STRING));
    assertThat(boundSymbol.name()).isEqualTo("rec<STRING>");
    assertThat(boundSymbol.fieldType("f1")).isEqualTo(VarType.STRING);
    assertThat(boundSymbol.fieldType("f2")).isEqualTo(VarType.STRING);
    assertThat(boundSymbol.varType()).isNotNull();
  }

  @Test
  public void bind_multipleunGenericFields() {
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", new TypeVariable("T"), null),
                new DeclarationNode("f2", new TypeVariable("U"), null)),
            null,
            ImmutableList.of("T", "U"));
    RecordSymbol unboundSymbol = new RecordSymbol(node);
    assertThat(unboundSymbol.varType()).isNotNull();

    RecordSymbol boundSymbol =
        unboundSymbol.bind(ImmutableMap.of("T", VarType.STRING, "U", VarType.INT));
    assertThat(boundSymbol.name()).isEqualTo("rec<STRING, INT>");
    assertThat(boundSymbol.fieldType("f1")).isEqualTo(VarType.STRING);
    assertThat(boundSymbol.fieldType("f2")).isEqualTo(VarType.INT);
    assertThat(boundSymbol.varType()).isNotNull();
  }

  @Test
  public void bind_boundAndUnboundFields() {
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", new TypeVariable("T"), null),
                new DeclarationNode("f2", VarType.STRING, null)),
            null,
            ImmutableList.of("T", "U"));
    RecordSymbol unboundSymbol = new RecordSymbol(node);
    assertThat(unboundSymbol.varType()).isNotNull();

    RecordSymbol boundSymbol =
        unboundSymbol.bind(ImmutableMap.of("T", VarType.STRING, "U", VarType.INT));
    assertThat(boundSymbol.name()).isEqualTo("rec<STRING, INT>");
    assertThat(boundSymbol.fieldType("f1")).isEqualTo(VarType.STRING);
    assertThat(boundSymbol.fieldType("f2")).isEqualTo(VarType.STRING);
    VarType varType = boundSymbol.varType();
    assertThat(varType).isNotNull();
    assertThat(varType).isInstanceOf(RecordReferenceType.class);
    RecordReferenceType rrt = (RecordReferenceType) varType;
    assertThat(rrt.actualTypes()).containsExactly(VarType.STRING, VarType.INT);
    RecordReferenceType unboundRrt = (RecordReferenceType) unboundSymbol.varType();
    assertThat(unboundRrt.typeArguments()).isNotEmpty();
  }

  @Test
  public void field_offsets() {
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", VarType.BOOL, null),
                new DeclarationNode("f2", VarType.INT, null)),
            null,
            ImmutableList.of());
    RecordSymbol symbol = new RecordSymbol(node);
    assertThat(symbol.allocatedSize()).isEqualTo(VarType.INT.size() + VarType.BOOL.size());
    assertThat(symbol.getField("f1").offset()).isEqualTo(0);
    assertThat(symbol.getField("f2").offset()).isEqualTo(VarType.BOOL.size());
  }

  @Test
  public void field_offsets_multiples_of_8() {
    ArrayType arrayType = new ArrayType(VarType.INT, 3);
    ArrayDeclarationNode arrayNode =
        new ArrayDeclarationNode("f5", arrayType, null, ConstNode.fromValue(3, VarType.INT, null));
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", VarType.BOOL, null),
                new DeclarationNode("f2", VarType.BOOL, null),
                new DeclarationNode("f3", VarType.STRING, null), // starts at 8
                new DeclarationNode("f4", VarType.SHORT, null), // starts at 16, ends at 18
                arrayNode // starts at 24
                ),
            null,
            ImmutableList.of());
    RecordSymbol symbol = new RecordSymbol(node);
    assertThat(symbol.allocatedSize()).isEqualTo(32);
    assertThat(symbol.getField("f1").offset()).isEqualTo(0);
    assertThat(symbol.getField("f2").offset()).isEqualTo(1);
    assertThat(symbol.getField("f3").offset()).isEqualTo(8);
    assertThat(symbol.getField("f4").offset()).isEqualTo(16);
    assertThat(symbol.getField("f5").offset()).isEqualTo(24);
  }

  @Test
  public void field_offsets_record_aligned() {
    RecordReferenceType refType = new RecordReferenceType("other", ImmutableList.of());
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", VarType.BOOL, null),
                new DeclarationNode("f2", refType, null)),
            null,
            ImmutableList.of());
    RecordSymbol symbol = new RecordSymbol(node);
    assertThat(symbol.allocatedSize()).isEqualTo(16);
    assertThat(symbol.getField("f1").offset()).isEqualTo(0);
    assertThat(symbol.getField("f2").offset()).isEqualTo(8);
  }

  @Test
  public void field_offsets_already_aligned() {
    RecordReferenceType refType = new RecordReferenceType("other", ImmutableList.of());
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", VarType.LONG, null),
                new DeclarationNode("f2", VarType.STRING, null),
                new DeclarationNode("f3", VarType.INT, null),
                new DeclarationNode("f4", VarType.INT, null),
                new DeclarationNode("f5", refType, null)),
            null,
            ImmutableList.of());
    RecordSymbol symbol = new RecordSymbol(node);
    assertThat(symbol.allocatedSize()).isEqualTo(32);
    assertThat(symbol.getField("f1").offset()).isEqualTo(0);
    assertThat(symbol.getField("f2").offset()).isEqualTo(8);
    assertThat(symbol.getField("f3").offset()).isEqualTo(16);
    assertThat(symbol.getField("f4").offset()).isEqualTo(20);
    assertThat(symbol.getField("f5").offset()).isEqualTo(24);
  }

  @Test
  public void field_offsets_consecutive_pointers() {
    ArrayType arrayType = new ArrayType(VarType.INT, 3);
    ArrayDeclarationNode arrayNode =
        new ArrayDeclarationNode("f2", arrayType, null, ConstNode.fromValue(3, VarType.INT, null));
    RecordReferenceType refType = new RecordReferenceType("other", ImmutableList.of());
    RecordDeclarationNode node =
        new RecordDeclarationNode(
            "rec",
            ImmutableList.of(
                new DeclarationNode("f1", VarType.STRING, null),
                arrayNode,
                new DeclarationNode("f3", refType, null)),
            null,
            ImmutableList.of());
    RecordSymbol symbol = new RecordSymbol(node);
    assertThat(symbol.allocatedSize()).isEqualTo(24);
    assertThat(symbol.getField("f1").offset()).isEqualTo(0);
    assertThat(symbol.getField("f2").offset()).isEqualTo(8);
    assertThat(symbol.getField("f3").offset()).isEqualTo(16);
  }
}
