package com.plasstech.lang.d2.codegen.x64;

import static com.google.common.truth.Truth.assertThat;

import org.junit.Before;
import org.junit.Test;

import com.google.common.collect.ImmutableList;
import com.plasstech.lang.d2.codegen.ConstEntry;
import com.plasstech.lang.d2.codegen.ConstantOperand;
import com.plasstech.lang.d2.codegen.DelegatingEmitter;
import com.plasstech.lang.d2.codegen.StringTable;
import com.plasstech.lang.d2.codegen.il.Op;
import com.plasstech.lang.d2.codegen.il.SysCall;
import com.plasstech.lang.d2.codegen.il.SysCall.Call;
import com.plasstech.lang.d2.codegen.testing.LocationUtils;
import com.plasstech.lang.d2.codegen.x64.testing.AsmUtils;
import com.plasstech.lang.d2.common.Labels;
import com.plasstech.lang.d2.type.VarType;

public class PrintCodeGeneratorTest {
  private DelegatingEmitter emitter = new DelegatingEmitter(new X64Emitter());
  private Registers registers = new Registers();
  private Labels labels = new Labels();
  private StringTable stringTable = new StringTable(labels);
  private Resolver resolver = new Resolver(registers, stringTable, null, emitter);
  private PrintCodeGenerator generator = new PrintCodeGenerator(resolver, stringTable, emitter);

  @Before
  public void setUp() {
    stringTable.add("hi");
  }

  @Test
  public void printStringConstant() {
    SysCall op = new SysCall(Call.PRINT, ConstantOperand.of("hi"));
    ImmutableList<String> code = generate(op);
    assertThat(code).containsAtLeast("mov RCX, CONST_hi_0", "call printf").inOrder();
    assertThat(code).doesNotContain("mov RCX, PRINTLN_STRING");
  }

  @Test
  public void printBoolConstant() {
    SysCall op = new SysCall(Call.PRINT, ConstantOperand.of(true));
    ImmutableList<String> code = generate(op);
    assertThat(code).containsAtLeast("mov RCX, PRINT_TRUE", "call printf").inOrder();
    assertThat(code).doesNotContain("call puts");
    assertThat(code).doesNotContain("mov RCX, PRINTLN_TRUE");
  }

  @Test
  public void printlnStringConstant() {
    SysCall op = new SysCall(Call.PRINTLN, ConstantOperand.of("hi"));
    ImmutableList<String> code = generate(op);
    assertThat(code).containsAtLeast("mov RCX, CONST_hi_0", "call puts").inOrder();
  }

  @Test
  public void printlnBoolConstant() {
    SysCall op = new SysCall(Call.PRINTLN, ConstantOperand.of(true));
    ImmutableList<String> code = generate(op);
    assertThat(code).containsAtLeast("mov RCX, PRINT_TRUE", "call puts").inOrder();
    assertThat(code).doesNotContain("call printf");
  }

  @Test
  public void printlnBoolFalseConstant() {
    SysCall op = new SysCall(Call.PRINTLN, ConstantOperand.of(false));
    ImmutableList<String> code = generate(op);
    assertThat(code).containsAtLeast("mov RCX, PRINT_FALSE", "call puts").inOrder();
    assertThat(code).doesNotContain("call printf");
  }

  @Test
  public void printlnBoolDynamic_reusesStringTable() {
    // assume there's already true or false in the string table
    stringTable.add("true");
    stringTable.add("false");
    ConstEntry<String> trueEntry = stringTable.lookup("true");
    ConstEntry<String> falseEntry = stringTable.lookup("false");

    SysCall op = new SysCall(Call.PRINTLN, LocationUtils.newMemoryAddress("b", VarType.BOOL));
    ImmutableList<String> code = generate(op);

    assertThat(code)
        .containsAtLeast(
            "mov RCX, " + falseEntry.name(),
            "mov RDX, " + trueEntry.name(),
            "cmovz RCX, RDX",
            "call puts")
        .inOrder();
    // No fallback
    assertThat(code).doesNotContain("PRINT_TRUE: db \"true\", 0");
    assertThat(code).doesNotContain("PRINT_FALSE: db \"false\", 0");
  }

  @Test
  public void printParameterizedMessage() {
    String message = "Bad call line %d col %d";
    stringTable.add(message);
    ConstEntry<String> entry = stringTable.lookup(message);
    SysCall op =
        new SysCall(message, ImmutableList.of(ConstantOperand.of(1), ConstantOperand.of(2)));
    ImmutableList<String> code = generate(op);
    assertThat(code)
        .containsAtLeast(
            "mov RCX, " + entry.name(), "mov DWORD EDX, 1", "mov DWORD R8d, 2", "call printf");
  }

  @Test
  public void printParameterizedMessageWithOperands() {
    String message = "Bad call line %d col %d index %d";
    stringTable.add(message);
    ConstEntry<String> entry = stringTable.lookup(message);
    SysCall op =
        new SysCall(
            message,
            ImmutableList.of(ConstantOperand.of(1), ConstantOperand.of(2), ConstantOperand.of(3)));
    ImmutableList<String> code = generate(op);
    assertThat(code)
        .containsAtLeast(
            "mov DWORD R9d, 3",
            "mov RCX, " + entry.name(),
            "mov DWORD EDX, 1",
            "mov DWORD R8d, 2",
            "call printf");
  }

  @Test
  public void printParameterizedMessageWithManyOperands() {
    String message = "Bad call line %d col %d index %d (was %d)";
    stringTable.add(message);
    ConstEntry<String> entry = stringTable.lookup(message);
    SysCall op =
        new SysCall(
            message,
            ImmutableList.of(
                ConstantOperand.of(1),
                ConstantOperand.of(2),
                ConstantOperand.of(3),
                ConstantOperand.of(4)));
    ImmutableList<String> code = generate(op);
    assertThat(code)
        .containsAtLeast(
            "mov DWORD R9d, 3",
            "mov DWORD ECX, 4",
            "push RCX",
            "mov RCX, " + entry.name(),
            "mov DWORD EDX, 1",
            "mov DWORD R8d, 2",
            "call printf");
  }

  private ImmutableList<String> generate(Op... ops) {
    for (Op op : ops) {
      op.accept(generator);
    }
    return AsmUtils.trimComments(emitter.all());
  }
}
