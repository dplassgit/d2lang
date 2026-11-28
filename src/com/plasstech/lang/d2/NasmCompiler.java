package com.plasstech.lang.d2;

import com.google.common.base.Joiner;
import com.plasstech.lang.d2.codegen.x64.NasmCodeGenerator;
import com.plasstech.lang.d2.codegen.x64.optimize.NasmOptimizer;
import com.plasstech.lang.d2.common.CompilationConfiguration;
import com.plasstech.lang.d2.phase.PhaseName;
import com.plasstech.lang.d2.phase.State;

/** Compiles source to optimized x64 NASM assembly. */
public class NasmCompiler {

  public State compile(CompilationConfiguration config) {
    State state = new ILCompiler().compile(config);
    if (state.error() || config.lastPhase().ordinal() < PhaseName.ASM_CODEGEN.ordinal()) {
      return state;
    }

    state = new NasmCodeGenerator().execute(state);
    if (config.codeGenDebugLevel() > 0 && state.asmCode() != null) {
      System.out.println("------------------------------");
      System.out.println("\nASM CODE:");
      System.out.println(Joiner.on("\n").join(state.asmCode()));
      System.out.println("------------------------------");
    }
    if (state.error() || config.lastPhase() == PhaseName.ASM_CODEGEN) {
      return state;
    }

    if (config.optimizeAsm()) {
      state = new NasmOptimizer(config.optDebugLevel()).execute(state);
    }
    return state;
  }
}
