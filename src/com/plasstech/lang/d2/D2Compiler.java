package com.plasstech.lang.d2;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;

import com.google.common.io.CharSink;
import com.google.common.io.CharSource;
import com.google.common.io.FileWriteMode;
import com.google.common.io.Files;
import com.google.devtools.common.options.OptionsParser;
import com.plasstech.lang.d2.codegen.x64.X64Assembler;
import com.plasstech.lang.d2.common.CompilationConfiguration;
import com.plasstech.lang.d2.common.D2Options;
import com.plasstech.lang.d2.common.D2RuntimeException;
import com.plasstech.lang.d2.phase.State;

/** Top-level driver for the compiler. See {@link D2Options} for options. */
public class D2Compiler {

  private static final String D2PATH = System.getenv("D2PATH");

  public static void main(String[] args) throws Exception {
    OptionsParser optionsParser = OptionsParser.newOptionsParser(D2Options.class);
    optionsParser.parseAndExitUponError(args);
    D2Options options = optionsParser.getOptions(D2Options.class);

    String sourceFilename = args[0];
    // 1. read file
    File sourceFile = new File(sourceFilename);
    CharSource charSource = Files.asCharSource(sourceFile, Charset.defaultCharset());
    String sourceCode = charSource.read();

    CompilationConfiguration config = createConfig(options, sourceCode);
    State state = compile(options, config);
    writeAsmAndLink(options, sourceFilename, state);
  }

  private static CompilationConfiguration createConfig(D2Options options, String sourceCode) {
    return CompilationConfiguration.builder()
        .setSourceCode(sourceCode)
        .setLexDebugLevel(options.debuglex)
        .setParseDebugLevel(options.debugparse)
        .setTypeDebugLevel(options.debugtype)
        .setCodeGenDebugLevel(options.debugcodegen)
        .setOptDebugLevel(options.debugopt)
        .setOptimize(options.optimize)
        .setOptimizeAsm(options.optimizeAsm)
        .setRuntimeChecks(options.runtimeChecks)
        .build();
  }

  private static State compile(D2Options options, CompilationConfiguration config) {
    State state = null;
    try {
      switch (options.target) {
        case x64:
          state = new NasmCompiler().compile(config);
          break;

        default:
          state = new ILCompiler().compile(config);
          state.stopOnError(options.showStackTraces);
          state =
              state.addException(
                  new D2RuntimeException(
                      "Cannot generate asm for " + options.target + " yet", null, "D2 Compiler"));
          state.stopOnError(options.debugcodegen > 0 || options.showStackTraces);
          break;
      }
    } catch (D2RuntimeException re) {
      if (state != null) {
        state.stopOnError(options.showStackTraces);
      }
    }
    if (state != null && state.error() && state.asmCode() == null) {
      state.stopOnError(options.showStackTraces);
    }
    return state;
  }

  private static void writeAsmAndLink(D2Options options, String sourceFilename, State state)
      throws IOException, InterruptedException {
    File dir = new File(System.getProperty("user.dir"));
    String baseName = Files.getNameWithoutExtension(sourceFilename);
    File asmFile = new File(dir, baseName + "." + options.target.extension);
    if (state.asmCode() != null) {
      if (asmFile.exists()) {
        asmFile.delete();
      }
      asmFile.createNewFile();

      CharSink charSink = Files.asCharSink(asmFile, Charset.defaultCharset(), FileWriteMode.APPEND);
      charSink.writeLines(state.asmCode(), "\n");
    }

    // Wait until now to throw the exception so that we've written the asm file.
    state.stopOnError(options.debugcodegen > 0 || options.showStackTraces);
    if (!options.compileOnly) {
      switch (options.target) {
        case x64:
          new X64Assembler(D2PATH).assemble(options, baseName, asmFile);
          break;

        default:
          state =
              state.addException(
                  new D2RuntimeException(
                      "Cannot assemble for " + options.target + " yet", null, "D2 Compiler"));
          state.stopOnError(options.debugcodegen > 0 || options.showStackTraces);
          break;
      }
    }
    if (!options.saveTemps) {
      asmFile.delete();
    }
    state.stopOnError(options.debugcodegen > 0 || options.showStackTraces);
  }
}
