package com.plasstech.lang.d2;

import static com.google.common.truth.Truth.assertThat;

import com.plasstech.lang.d2.common.CompilationConfiguration;
import com.plasstech.lang.d2.phase.PhaseName;
import com.plasstech.lang.d2.phase.State;
import org.junit.Test;

public class NasmCompilerTest {
  private final NasmCompiler compiler = new NasmCompiler();

  @Test
  public void stopBeforeAsmCodegen() {
    CompilationConfiguration config =
        CompilationConfiguration.builder()
            .setLastPhase(PhaseName.IL_CODEGEN)
            .setSourceCode("hi=3")
            .build();
    State result = compiler.compile(config);
    assertThat(result.error()).isFalse();
    assertThat(result.lastIlCode()).isNotNull();
    assertThat(result.asmCode()).isNull();
  }

  @Test
  public void asmCodegenOnly() {
    CompilationConfiguration config =
        CompilationConfiguration.builder()
            .setCodeGenDebugLevel(2)
            .setLastPhase(PhaseName.ASM_CODEGEN)
            .setSourceCode("hi=3 println hi")
            .build();
    State result = compiler.compile(config);
    assertThat(result.error()).isFalse();
    assertThat(result.asmCode()).isNotNull();
  }

  @Test
  public void asmOptimize() {
    CompilationConfiguration config =
        CompilationConfiguration.builder()
            .setOptDebugLevel(2)
            .setOptimize(true)
            .setOptimizeAsm(true)
            .setLastPhase(PhaseName.ASM_OPTIMIZE)
            .setSourceCode("f:proc(a:int, b:int) {c=a+b d=(a+b)*(a+b)+c println d} f(1, 2)")
            .build();
    State result = compiler.compile(config);
    assertThat(result.error()).isFalse();
    assertThat(result.asmCode()).isNotNull();
  }

  @Test
  public void compileErrorStopsBeforeCodegen() {
    CompilationConfiguration config =
        CompilationConfiguration.builder().setSourceCode("a = 'hi' + 3").build();
    State result = compiler.compile(config);
    assertThat(result.error()).isTrue();
    assertThat(result.asmCode()).isNull();
  }
}
