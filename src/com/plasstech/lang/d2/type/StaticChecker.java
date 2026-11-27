package com.plasstech.lang.d2.type;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Stack;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.plasstech.lang.d2.common.D2RuntimeException;
import com.plasstech.lang.d2.common.InvalidIndexException;
import com.plasstech.lang.d2.common.Position;
import com.plasstech.lang.d2.common.TokenType;
import com.plasstech.lang.d2.parse.node.ArrayDeclarationNode;
import com.plasstech.lang.d2.parse.node.ArrayLiteralNode;
import com.plasstech.lang.d2.parse.node.ArraySetNode;
import com.plasstech.lang.d2.parse.node.AssignmentNode;
import com.plasstech.lang.d2.parse.node.BinOpNode;
import com.plasstech.lang.d2.parse.node.BlockNode;
import com.plasstech.lang.d2.parse.node.CallNode;
import com.plasstech.lang.d2.parse.node.ConstNode;
import com.plasstech.lang.d2.parse.node.DeclarationNode;
import com.plasstech.lang.d2.parse.node.DefaultNodeVisitor;
import com.plasstech.lang.d2.parse.node.ExitNode;
import com.plasstech.lang.d2.parse.node.ExprNode;
import com.plasstech.lang.d2.parse.node.ExternProcedureNode;
import com.plasstech.lang.d2.parse.node.FieldSetNode;
import com.plasstech.lang.d2.parse.node.IfNode;
import com.plasstech.lang.d2.parse.node.IfNode.Case;
import com.plasstech.lang.d2.parse.node.IncDecNode;
import com.plasstech.lang.d2.parse.node.LValueNode;
import com.plasstech.lang.d2.parse.node.NewNode;
import com.plasstech.lang.d2.parse.node.Node;
import com.plasstech.lang.d2.parse.node.NodeVisitor;
import com.plasstech.lang.d2.parse.node.PrintNode;
import com.plasstech.lang.d2.parse.node.ProcedureNode;
import com.plasstech.lang.d2.parse.node.ProcedureNode.Parameter;
import com.plasstech.lang.d2.parse.node.ProgramNode;
import com.plasstech.lang.d2.parse.node.RecordDeclarationNode;
import com.plasstech.lang.d2.parse.node.ReturnNode;
import com.plasstech.lang.d2.parse.node.StatementNode;
import com.plasstech.lang.d2.parse.node.UnaryNode;
import com.plasstech.lang.d2.parse.node.VariableNode;
import com.plasstech.lang.d2.parse.node.VariableSetNode;
import com.plasstech.lang.d2.parse.node.WhileNode;
import com.plasstech.lang.d2.phase.Errors;
import com.plasstech.lang.d2.phase.Phase;
import com.plasstech.lang.d2.phase.State;

public class StaticChecker extends DefaultNodeVisitor implements Phase {
  public static final String RANGE_INDEX_OUT_OF_RANGE =
      "RANGE variable '%s' index must be 0 or 1; was %d";

  // also works for bytes and longs
  private static final Set<TokenType> INTEGRAL_OPERATORS =
      ImmutableSet.of(
          TokenType.EQEQ,
          TokenType.LT,
          TokenType.GT,
          TokenType.LEQ,
          TokenType.GEQ,
          TokenType.NEQ,
          TokenType.DIV,
          TokenType.MINUS,
          TokenType.MOD,
          TokenType.MULT,
          TokenType.PLUS,
          TokenType.SHIFT_LEFT,
          TokenType.SHIFT_RIGHT,
          TokenType.BIT_OR,
          TokenType.BIT_XOR,
          TokenType.BIT_AND);

  // Can use colon (range) on ints only because reasons.
  private static final Set<TokenType> INT_OPERATORS =
      ImmutableSet.<TokenType>builder().addAll(INTEGRAL_OPERATORS).add(TokenType.COLON).build();

  private static final Set<TokenType> DOUBLE_OPERATORS =
      ImmutableSet.of(
          TokenType.EQEQ,
          TokenType.LT,
          TokenType.GT,
          TokenType.LEQ,
          TokenType.GEQ,
          TokenType.NEQ,
          TokenType.DIV,
          TokenType.MINUS,
          TokenType.MULT,
          TokenType.PLUS);

  private static final Set<TokenType> STRING_OPERATORS =
      ImmutableSet.of(
          TokenType.EQEQ,
          TokenType.LT,
          TokenType.GT,
          TokenType.LEQ,
          TokenType.GEQ,
          TokenType.NEQ,
          TokenType.PLUS,
          TokenType.LBRACKET,
          TokenType.NULL_COALESCE // ??
          /** Token.Type.MOD // eventually */
          );

  private static final Set<TokenType> BOOL_OPERATORS =
      ImmutableSet.of(
          TokenType.LT,
          TokenType.LEQ,
          TokenType.EQEQ,
          TokenType.GT,
          TokenType.GEQ,
          TokenType.NEQ,
          TokenType.AND,
          TokenType.OR,
          TokenType.XOR);

  private static final Set<TokenType> NULL_OPERATORS =
      // Can add null to a string.
      ImmutableSet.of(TokenType.EQEQ, TokenType.NEQ, TokenType.NULL_COALESCE, TokenType.PLUS);

  // NOTE: Does not include arrays or records.
  private static final Map<VarType, Set<TokenType>> OPERATORS_BY_LEFT_VARTYPE =
      ImmutableMap.<VarType, Set<TokenType>>builder()
          .put(VarType.BOOL, BOOL_OPERATORS)
          .put(VarType.BYTE, INTEGRAL_OPERATORS)
          .put(VarType.DOUBLE, DOUBLE_OPERATORS)
          .put(VarType.INT, INT_OPERATORS)
          .put(VarType.LONG, INTEGRAL_OPERATORS)
          .put(VarType.NULL, NULL_OPERATORS)
          .put(VarType.STRING, STRING_OPERATORS)
          .build();

  private static final ImmutableSet<TokenType> INT_UNARY_OPERATORS =
      ImmutableSet.of(TokenType.MINUS, TokenType.PLUS, TokenType.BIT_NOT, TokenType.CHR);

  private static final ImmutableSet<TokenType> DOUBLE_UNARY_OPERATORS =
      ImmutableSet.of(TokenType.MINUS, TokenType.PLUS);

  private static final ImmutableSet<TokenType> STRING_UNARY_OPERATORS =
      ImmutableSet.of(TokenType.LENGTH, TokenType.ASC);

  private static final ImmutableSet<TokenType> BOOL_UNARY_OPERATORS =
      ImmutableSet.of(TokenType.NOT);

  private static final Map<VarType, ImmutableSet<TokenType>> UNARY_OPERATORS_BY_VARTYPE =
      ImmutableMap.<VarType, ImmutableSet<TokenType>>builder()
          .put(VarType.BOOL, BOOL_UNARY_OPERATORS)
          .put(VarType.BYTE, INT_UNARY_OPERATORS)
          .put(VarType.DOUBLE, DOUBLE_UNARY_OPERATORS)
          .put(VarType.INT, INT_UNARY_OPERATORS)
          .put(VarType.LONG, INT_UNARY_OPERATORS)
          .put(VarType.STRING, STRING_UNARY_OPERATORS)
          .build();

  private static final Set<TokenType> RECORD_COMPARATORS =
      ImmutableSet.of(TokenType.EQEQ, TokenType.NEQ);

  private static final ImmutableSet<TokenType> COMPARISION_OPERATORS =
      ImmutableSet.of(
          TokenType.EQEQ, TokenType.LT, TokenType.GT, TokenType.LEQ, TokenType.GEQ, TokenType.NEQ);

  /** VarTypes that can be compared using COMPARISON_OPERATORS */
  private static final ImmutableSet<VarType> COMPARABLE_VARTYPES =
      ImmutableSet.of(VarType.BYTE, VarType.DOUBLE, VarType.INT, VarType.LONG, VarType.STRING);

  private static final Set<TokenType> ARRAY_OPERATORS =
      ImmutableSet.of(TokenType.EQEQ, TokenType.NEQ, TokenType.LBRACKET, TokenType.NULL_COALESCE);

  private ProgramNode root;

  private SymbolTable symbolTable = new SymbolTable();
  private SymbolTable globals = symbolTable;
  private final Stack<ProcSymbol> procedures = new Stack<>();
  private final Set<ProcSymbol> needsReturn = new HashSet<>();
  private final Errors errors = new Errors();

  @Override
  public State execute(State input) {
    assert input.programNode() != null;
    root = input.programNode();
    TypeCheckResult result = execute();
    return input.addTypecheckResult(result);
  }

  private TypeCheckResult execute() {
    // this sets up the (local) symbol tables for each procedure.
    NodeVisitor procGatherer = new ProcGatherer(symbolTable);
    try {
      root.accept(procGatherer);
    } catch (D2RuntimeException e) {
      return new TypeCheckResult(e);
    }

    NodeVisitor recordGatherer = new RecordGatherer(symbolTable);
    try {
      root.accept(recordGatherer);
    } catch (D2RuntimeException e) {
      return new TypeCheckResult(e);
    }

    try {
      root.accept(this);
      if (!procedures.isEmpty()) {
        ProcSymbol top = procedures.peek();
        errors.add(
            new TypeException(
                top.position(), "Still in PROC '%s'. (This should never happen)", top.name()));
      }
      if (errors.hasErrors()) {
        return new TypeCheckResult(errors);
      }
      return new TypeCheckResult(symbolTable);
    } catch (D2RuntimeException e) {
      e.printStackTrace();
      errors.add(e);
      return new TypeCheckResult(errors);
    } catch (IllegalArgumentException e) {
      // Closes #217 once and for all. BUT... ONCE AND FOR ALL.
      e.printStackTrace();
      errors.add(new D2RuntimeException(e.getMessage(), root.position(), "INTERNAL ERROR"));
      return new TypeCheckResult(errors);
    } catch (RuntimeException e) {
      e.printStackTrace();
      errors.add(new D2RuntimeException(e.getMessage(), root.position(), "INTERNAL ERROR"));
      return new TypeCheckResult(errors);
    }
  }

  @Override
  public void visit(PrintNode node) {
    Node expr = node.expr();
    expr.accept(this);
    if (expr.varType() == VarType.VOID) {
      errors.add(new TypeException(expr.position(), "Cannot print VOID expression %s", expr));
    }
    if (expr.varType().isUnknown()) {
      errors.add(new TypeException(expr.position(), "Indeterminable type for %s", expr));
    }
  }

  @Override
  public void visit(ArrayLiteralNode node) {
    // Make sure all element types are the same.
    ArrayType arrayType = node.arrayType();
    VarType baseType = arrayType.baseType();
    int i = 0;
    for (ExprNode element : node.elements()) {
      element.accept(this);
      if (element.varType().isUnknown()) {
        errors.add(new TypeException(element.position(), "Indeterminable type for %s", element));
      }

      // this may fail for records, bleah.
      if (element.varType() != baseType) {
        errors.add(
            new TypeException(
                element.position(),
                "Inconsistent type in array literal; expected %s but element %d was %s",
                baseType,
                i,
                element.varType()));
      }
      i++;
    }
  }

  @Override
  public void visit(AssignmentNode node) {
    // Make sure that the left = right

    Node right = node.expr();
    right.accept(this);
    if (right.varType().isUnknown()) {
      errors.add(new TypeException(right.position(), "Indeterminable type for %s", right));
      return;
    }
    if (right.varType() == VarType.VOID) {
      errors.add(
          new TypeException(right.position(), "Cannot assign value of VOID expression %s", right));
      return;
    }

    LValueNode lvalue = node.lvalue();
    lvalue.accept(new LValueNodeVisitor(lvalue, right));

    // TODO: why do we need variable.vartype, node.vartype and symbol.type?
    node.setVarType(right.varType());
  }

  @Override
  public void visit(VariableNode node) {
    if (node.varType().isUnknown()) {
      // Look up variable in the (current) symbol table, and set it in the node.
      VarType existingType = symbolTable.lookupRecursive(node.name());
      if (!existingType.isUnknown()) {
        Symbol symbol = symbolTable.getRecursive(node.name());
        if (symbol.storage() == SymbolStorage.GLOBAL && !procedures.isEmpty()) {
          // Globals can be referenced inside a proc without being assigned.
        } else if (symbol == null || !symbol.isAssigned()) {
          // can't use it
          errors.add(
              new TypeException(
                  node.position(), "Variable '%s' used before assignment", node.name()));
          return;
        }
        node.setVarType(existingType);
      }
    } else if (node.name().equals("ARGS")) {
      VarType type = globals.lookupRecursive(node.name());
      if (type == VarType.UNKNOWN) {
        // put it in the global symbol table
        globals.declare(node.name(), node.varType());
      }
    }
  }

  @Override
  public void visit(CallNode node) {
    // 1. make sure the function is really a function
    Symbol maybeProc = symbolTable.getRecursive(node.procName());
    if (maybeProc == null || maybeProc.varType() != VarType.PROC) {
      errors.add(new TypeException(node.position(), "PROC '%s' is undefined", node.procName()));
      return;
    }
    ProcSymbol proc = (ProcSymbol) maybeProc;

    // 2. make sure the arg length is right.
    if (proc.formals().size() != node.actuals().size()) {
      errors.add(
          new TypeException(
              node.position(),
              "Wrong number of arguments in call to PROC '%s': found %d, expected %d",
              node.procName(),
              node.actuals().size(),
              proc.formals().size()));
    }
    // 3. eval parameter expressions.
    node.actuals().forEach(actual -> actual.accept(this));

    // 3b. Resolve or infer type arguments for generic procedures.
    Map<String, VarType> typeBindings = ImmutableMap.of();
    if (!proc.isGeneric()) {
      // Non-generic procedures cannot be called with explicit type arguments.
      if (!node.actualTypes().isEmpty()) {
        errors.add(
            new TypeException(
                node.position(),
                "Cannot pass type arguments to non-generic PROC '%s'",
                node.procName()));
        return;
      }
    } else if (!node.actualTypes().isEmpty()) {
      // Explicit type arguments were provided at the call site (e.g., f<int>(3)).
      if (node.actualTypes().size() != proc.formalTypeVariables().size()) {
        errors.add(
            new TypeException(
                node.position(),
                "Wrong number of type arguments in call to PROC '%s': found %d, expected %d",
                node.procName(),
                node.actualTypes().size(),
                proc.formalTypeVariables().size()));
        return;
      }
      ImmutableMap.Builder<String, VarType> builder = ImmutableMap.builder();
      for (int i = 0; i < node.actualTypes().size(); ++i) {
        VarType actualType = node.actualTypes().get(i);
        // Ensure any record type arguments are registered in the symbol table.
        validatePossibleRecordType("type argument " + actualType.name(), actualType, node.position());
        builder.put(proc.formalTypeVariables().get(i), actualType);
      }
      typeBindings = builder.build();
    } else {
      // Explicit type arguments were omitted (e.g., f(3)); infer them from actual arguments.
      Map<String, VarType> inferred = new HashMap<>();
      boolean ok = true;
      for (int i = 0; i < Math.min(proc.formals().size(), node.actuals().size()); ++i) {
        if (!inferTypeVariables(
            proc.formal(i).varType(),
            node.actuals().get(i).varType(),
            inferred,
            proc.name(),
            node.position())) {
          ok = false;
        }
      }
      if (!ok) {
        return;
      }
      // Verify that every formal type parameter was resolved from at least one argument.
      for (String formalTypeVar : proc.formalTypeVariables()) {
        if (!inferred.containsKey(formalTypeVar)) {
          errors.add(
              new TypeException(
                  node.position(),
                  "Could not infer type argument for type parameter '%s' in call to PROC '%s'",
                  formalTypeVar,
                  proc.name()));
          return;
        }
      }
      typeBindings = inferred;
    }

    // 4. for each param, if param type is unknown, set it from the expr if possible
    for (int i = 0; i < Math.min(proc.formals().size(), node.actuals().size()); ++i) {
      ParamSymbol formal = proc.formal(i);
      ExprNode actual = node.actuals().get(i);
      VarType formalType = substitute(formal.varType(), typeBindings);
      if (formalType.isRecord()) {
        validatePossibleRecordType("parameter " + formal.name(), formalType, node.position());
      }
      if (formalType.isUnknown()) {
        if (actual.varType().isUnknown()) {
          errors.add(
              new TypeException(
                  node.position(),
                  "Indeterminable type for parameter '%s' of PROC '%s'",
                  formal.name(),
                  proc.name()));
        } else {
          formal.setVarType(actual.varType());
        }
      }
      // 5. make sure expr types == param types
      if (!formalType.compatibleWith(actual.varType())) {
        errors.add(
            new TypeException(
                node.position(),
                "Incorrect type of parameter '%s' to PROC '%s': found %s, expected %s",
                formal.name(),
                proc.name(),
                actual.varType(),
                formalType));
        return;
      }
    }
    // 6. set the type of the expression to the return type of the node
    VarType returnType = substitute(proc.returnType(), typeBindings);
    if (returnType.isRecord()) {
      validatePossibleRecordType("return type", returnType, node.position());
    }
    node.setVarType(returnType);
  }

  /**
   * Recursively unifies {@code formalType} against {@code actualType} to infer concrete bindings
   * for formal type variables.
   *
   * @return {@code false} if an inconsistent type binding was detected and recorded as an error.
   */
  private boolean inferTypeVariables(
      VarType formalType,
      VarType actualType,
      Map<String, VarType> bindings,
      String procName,
      Position position) {
    if (actualType.isUnknown()) {
      return true;
    }
    if (formalType.isTypeVariable()) {
      // Direct type variable (e.g., T): bind or verify consistency with previous binding.
      String typeVarName = formalType.name();
      VarType existing = bindings.get(typeVarName);
      if (existing != null) {
        if (!existing.compatibleWith(actualType)) {
          errors.add(
              new TypeException(
                  position,
                  "Inconsistent type inferred for type parameter '%s' of PROC '%s': saw %s, previously inferred %s",
                  typeVarName,
                  procName,
                  actualType,
                  existing));
          return false;
        }
      } else {
        bindings.put(typeVarName, actualType);
      }
      return true;
    }
    if (formalType instanceof RecordReferenceType formalRrt && formalRrt.isGeneric()) {
      // Generic record parameter (e.g., r<T>): match base name and unify type arguments.
      if (actualType instanceof RecordReferenceType actualRrt
          && actualRrt.baseName().equals(formalRrt.baseName())
          && actualRrt.typeArguments().size() == formalRrt.typeArguments().size()) {
        for (int i = 0; i < formalRrt.typeArguments().size(); ++i) {
          if (!inferTypeVariables(
              formalRrt.typeArguments().get(i),
              actualRrt.typeArguments().get(i),
              bindings,
              procName,
              position)) {
            return false;
          }
        }
      }
      return true;
    }
    if (formalType.isArray() && actualType.isArray()) {
      // Array parameter (e.g., T[]): match dimensions and unify base element type.
      ArrayType formalArr = (ArrayType) formalType;
      ArrayType actualArr = (ArrayType) actualType;
      if (formalArr.dimensions() == actualArr.dimensions()) {
        return inferTypeVariables(
            formalArr.baseType(), actualArr.baseType(), bindings, procName, position);
      }
    }
    return true;
  }

  /**
   * Substitutes type variables in {@code type} using {@code bindings}, recursively transforming
   * generic record references and array base types.
   */
  private static VarType substitute(VarType type, Map<String, VarType> bindings) {
    if (bindings.isEmpty()) {
      return type;
    }
    if (type.isTypeVariable()) {
      return bindings.getOrDefault(type.name(), type);
    }
    if (type instanceof RecordReferenceType rrt && rrt.isGeneric()) {
      List<VarType> actuals =
          rrt.typeArguments().stream().map(arg -> substitute(arg, bindings)).toList();
      return new RecordReferenceType(rrt.baseName(), actuals);
    }
    if (type.isArray()) {
      ArrayType at = (ArrayType) type;
      return new ArrayType(substitute(at.baseType(), bindings), at.dimensions());
    }
    return type;
  }

  @Override
  public void visit(BinOpNode node) {
    // Make sure that the left type = right type, mostly.
    ExprNode left = node.left();
    left.accept(this);

    ExprNode right = node.right();
    if (node.operator() != TokenType.DOT) {
      // The RHS of a field dereference will be checked down below.
      right.accept(this);
    }

    VarType leftType = left.varType();
    if (leftType.isUnknown()) {
      errors.add(new TypeException(left.position(), "Indeterminable type for expression %s", left));
      // stop here, because it's only going to get worse
      return;
    }

    // Only care if RHS is unknown if it's not DOT, because fields are not exactly like variables
    TokenType operator = node.operator();
    VarType rightType = right.varType();
    if (operator != TokenType.DOT && rightType.isUnknown()) {
      errors.add(
          new TypeException(right.position(), "Indeterminable type for expression %s", right));
      // stop here, because it's only going to get worse
      return;
    }

    // Check that they're not trying to, for example, multiply booleans
    Set<TokenType> operators = OPERATORS_BY_LEFT_VARTYPE.get(leftType);
    if (operators != null && !operators.contains(operator)) {
      errors.add(
          new TypeException(
              left.position(),
              "Cannot apply %s operator to left operand of type %s",
              operator,
              leftType));
      return;
    }

    if (operator == TokenType.DOT) {
      // Now get the record from the symbol table.
      RecordReferenceType rrt = (RecordReferenceType) leftType;
      String recordName = rrt.fqName();
      RecordSymbol recordSymbol = symbolTable.getRecursive(recordName, RecordSymbol.class);
      if (recordSymbol == null) {
        errors.add(new TypeException(left.position(), "Unknown RECORD type '%s'", recordName));
        return;
      }
      if (!(right instanceof VariableNode)) {
        errors.add(
            new TypeException(
                right.position(),
                "Cannot use expression %s to get field of RECORD type %s",
                right,
                recordName));
        return;
      }
      // make sure RHS is a field in record
      String fieldName = ((VariableNode) right).name();
      VarType fieldType = recordSymbol.fieldType(fieldName);
      if (fieldType == VarType.UNKNOWN) {
        errors.add(
            new TypeException(
                right.position(),
                "Cannot get unknown field %s of RECORD type %s",
                fieldName,
                recordSymbol.name()));
        return;
      }
      node.setVarType(fieldType);
      // NOTE: RETURN
      return;
    }

    if (leftType.isArray() && !ARRAY_OPERATORS.contains(operator)) {
      errors.add(
          new TypeException(
              left.position(), "Cannot apply %s operator to ARRAY expression", operator));
      return;
    }

    if (operator == TokenType.LBRACKET) {
      if (leftType == VarType.RANGE && rightType != VarType.INT) {
        errors.add(
            new TypeException(
                right.position(),
                "Index of %s variable '%s' must be INT; was %s",
                leftType.toString(),
                left,
                rightType));
        return;
      }
      if (leftType.isArray() && rightType != VarType.INT) {
        errors.add(
            new TypeException(
                right.position(),
                "Index of ARRAY variable '%s' must be INT; was %s",
                left,
                rightType));
        return;
      }
      if (leftType == VarType.STRING && rightType != VarType.INT && rightType != VarType.RANGE) {
        errors.add(
            new TypeException(
                right.position(),
                "Index of STRING variable '%s' must be INT or RANGE; was %s",
                left,
                rightType));
        return;
      }
      if (right.isConstant()) {
        ConstNode<Integer> index = (ConstNode<Integer>) right;
        if (index.value() < 0) {
          errors.add(
              new TypeException(
                  right.position(),
                  "Index of %s variable '%s' must be non-negative; was %d",
                  left.varType().name().toUpperCase(),
                  left,
                  index.value()));
        }
      }

      if (leftType == VarType.STRING) {
        node.setVarType(VarType.STRING);
        // NOTE RETURN
        return;
      }
      if (leftType == VarType.RANGE) {
        // if index is constant, make sure it's 0 or 1
        Optional<Integer> maybeConstantIndex = assertNotNegativeConst(right, "Range index");
        maybeConstantIndex.ifPresent(
            value -> {
              // we know it's not negative.
              if (value > 1) {
                errors.add(
                    new InvalidIndexException(
                        right.position(), RANGE_INDEX_OUT_OF_RANGE, left, value));
              }
            });
        node.setVarType(VarType.INT);
        // NOTE RETURN
        return;
      }
      if (leftType.isUnknown()) {
        // TODO: write a test for this block
        errors.add(
            new TypeException(left.position(), "Indeterminable type used as ARRAY: %s", left));
        // note return; can't do anything.
        return;
      }

      // bug #214
      if (!(leftType instanceof ArrayType)) {
        errors.add(new TypeException(left.position(), "%s cannot be used as ARRAY", leftType));
        return;
      }
      // TODO: Generalize this, e.g., have a "baseType" method on VarType
      ArrayType arrayType = (ArrayType) leftType;
      node.setVarType(arrayType.baseType());
      // NOTE RETURN
      return;

    } else if (!leftType.compatibleWith(rightType)) {
      errors.add(
          new TypeException(
              left.position(),
              "Incompatible types for operator %s; left operand is %s but right is %s",
              operator,
              leftType,
              rightType));
      // All bets are off if left and right are not compatible
      return;
    }

    if (operator == TokenType.NULL_COALESCE) {
      if (leftType.isNull()) {
        node.setVarType(rightType);
      } else {
        node.setVarType(leftType);
      }
      return;
    }

    if ((COMPARABLE_VARTYPES.contains(leftType) && COMPARISION_OPERATORS.contains(operator))
        || (leftType.isArray() && ARRAY_OPERATORS.contains(operator))
        || ((leftType.isRecord() || leftType.isNull()) && RECORD_COMPARATORS.contains(operator))) {
      node.setVarType(VarType.BOOL);
      return;
    }

    if (leftType.isUnknown()) {
      // TODO: write a test for this block
      // Can't do much more. Fixed bug #204
      return;
    }

    if (operator == TokenType.COLON) {
      Optional<Integer> leftConstant = assertNotNegativeConst(left, "RANGE values");
      Optional<Integer> rightConstant = assertNotNegativeConst(right, "RANGE values");
      if (leftConstant.isPresent()
          && rightConstant.isPresent()
          && leftConstant.get() > rightConstant.get()) {
        errors.add(
            new TypeException(
                left.position(),
                "RANGE values must be non-descending; was %d:%d",
                leftConstant.get(),
                rightConstant.get()));
      }
      node.setVarType(VarType.RANGE);
      // Good.
      return;
    }

    node.setVarType(leftType);
  }

  private Optional<Integer> assertNotNegativeConst(ExprNode node, String objectType) {
    if (node.isConstant()) {
      ConstNode<Integer> constNode = (ConstNode<Integer>) node;
      int value = constNode.value();
      if (value < 0) {
        errors.add(
            new TypeException(
                node.position(), "%s must be non-negative; was %d", objectType, value));
      }
      return Optional.of(value);
    }
    return Optional.empty();
  }

  @Override
  public void visit(NewNode node) {
    VarType type = node.varType();
    String recordName = node.fullyQualifiedRecordName();
    if (validatePossibleRecordType(recordName, type, node.position())) {
      // make sure all the actual types are real
      for (VarType actual : node.actualTypes()) {
        if (actual.isTypeVariable()) {
          errors.add(
              new TypeException(
                  node.position(),
                  "Cannot use unbound actual type %s in NEW RECORD %s",
                  actual.name(),
                  recordName));
        }
        if (actual instanceof RecordReferenceType ref) {
          // make sure it exists
          validatePossibleRecordType("actual type " + ref.name(), actual, node.position());
        }
      }
    }
  }

  @Override
  public void visit(UnaryNode node) {
    Node expr = node.expr();
    expr.accept(this);

    VarType exprType = expr.varType();
    if (exprType.isUnknown()) {
      errors.add(new TypeException(expr.position(), "Indeterminable type for expression %s", expr));
      return;
    }
    if (exprType.isNull()) {
      errors.add(
          new TypeException(
              expr.position(), "Cannot apply %s operator to NULL expression", node.operator()));
      return;
    }

    // Check that they're not trying to negate a boolean or "not" an int.
    ImmutableSet<TokenType> operators = UNARY_OPERATORS_BY_VARTYPE.get(exprType);
    if (operators != null && !operators.contains(node.operator())) {
      errors.add(
          new TypeException(
              node.position(),
              "Cannot apply %s operator to %s expression",
              node.operator(),
              exprType));
      return;
    }

    // Extra checks for some operators:
    switch (node.operator()) {
      case LENGTH:
        if (exprType != VarType.STRING && !exprType.isArray()) {
          // TODO: write a test for this block
          errors.add(
              new TypeException(
                  expr.position(), "Cannot apply LENGTH function to %s expression", exprType));
        }
        node.setVarType(VarType.INT);
        break;

      case ASC:
        node.setVarType(VarType.INT);
        break;

      case CHR:
        node.setVarType(VarType.STRING);
        break;

      default:
        // Output type is the same as input type, except for cases, above.
        node.setVarType(exprType);
        break;
    }
  }

  @Override
  public void visit(IfNode node) {
    Set<Node> conditions = new HashSet<>();
    for (IfNode.Case ifCase : node.cases()) {
      Node condition = ifCase.condition();
      condition.accept(this);
      if (condition.varType() != VarType.BOOL) {
        errors.add(
            new TypeException(
                condition.position(),
                "Cannot use %s expression in IF or ELIF; must be BOOL",
                condition.varType()));
      }
      if (conditions.contains(condition)) {
        errors.add(
            new TypeException(
                condition.position(), "Duplicate expression %s in IF/ELIF", condition));
      }
      conditions.add(condition);
      ifCase.block().accept(this);
    }
    node.elseBlock().ifPresent(block -> block.accept(this));
  }

  @Override
  public void visit(WhileNode node) {
    Node condition = node.condition();
    condition.accept(this);
    if (condition.varType() != VarType.BOOL) {
      errors.add(
          new TypeException(
              condition.position(),
              "Cannot use %s expression in WHILE; must be BOOL",
              condition.varType()));
    }
    if (node.doStatement().isPresent()) {
      node.doStatement().get().accept(this);
    }
    node.block().accept(this);
  }

  @Override
  public void visit(DeclarationNode node) {
    // Don't go up to the parent symbol table; this allows scoping
    VarType existingType = symbolTable.lookup(node.name());
    if (!existingType.isUnknown()) {
      errors.add(
          new TypeException(
              node.position(),
              "Variable '%s' already declared as %s, cannot be redeclared as %s",
              node.name(),
              existingType.name(),
              node.varType()));
      return;
    }
    // gotta make sure it exists
    if (validatePossibleRecordType(node.name(), node.varType(), node.position())) {
      symbolTable.declare(node.name(), node.varType());
    }
  }

  /**
   * Returns false if it's a record type that is invalid, true otherwise (not a record type, or a
   * valid record)
   */
  private boolean validatePossibleRecordType(
      String nameForMessage, VarType type, Position position) {
    if (type instanceof RecordReferenceType recordReferenceType) {
      String recordName = recordReferenceType.fqName();
      RecordSymbol symbol = symbolTable.getRecursive(recordName, RecordSymbol.class);
      if (symbol == null) {
        // Try it with the base name
        recordName = recordReferenceType.baseName();
        symbol = symbolTable.getRecursive(recordName, RecordSymbol.class);
        if (symbol == null) {
          errors.add(
              new TypeException(
                  position,
                  "Cannot declare variable '%s' as unknown RECORD type %s",
                  nameForMessage,
                  recordName));
          // invalid record, bad.
          return false;
        }
      }

      // Bind the thing in the thing
      ImmutableList<VarType> actualTypes = recordReferenceType.actualTypes();
      ImmutableList<String> formalTypeNames = symbol.formalTypeVariables();
      // Check that # of actual type variables matches the # of formal type variables.
      if (actualTypes.size() != formalTypeNames.size()) {
        errors.add(
            new TypeException(
                position,
                "Wrong number of type arguments for RECORD %s; saw %d, expected %d",
                recordName,
                actualTypes.size(),
                formalTypeNames.size()));
        return false;
      }
      // bind them
      if (symbol.isGeneric() && !symbol.isBound()) {
        Map<String, VarType> bindings = new HashMap<>();
        for (int i = 0; i < actualTypes.size(); ++i) {
          bindings.put(formalTypeNames.get(i), actualTypes.get(i));
        }
        RecordSymbol boundRecord = symbol.bind(bindings);
        // Use the table where the symbol was created.
        SymbolTable originalTable = symbolTable.getOwner(symbol);
        if (originalTable == null) {
          originalTable = symbolTable;
        }
        originalTable.declareBoundRecordSymbol(boundRecord);
      }
    }
    // valid: either valid record, or not a record.
    return true;
  }

  @Override
  public void visit(ArrayDeclarationNode node) {
    // Don't go up to the parent symbol table; this allows scoping
    VarType existingType = symbolTable.lookup(node.name());
    if (!existingType.isUnknown()) {
      // TODO: write a test for this block
      errors.add(
          new TypeException(
              node.position(),
              "Variable '%s' already declared as %s, cannot be redeclared as %s",
              node.name(),
              existingType.name(),
              node.varType()));
      return;
    }

    // Make sure size type is int
    ExprNode arraySizeExpr = node.sizeExpr();
    arraySizeExpr.accept(this);
    if (arraySizeExpr.varType().isUnknown()) {
      errors.add(
          new TypeException(
              arraySizeExpr.position(),
              "Indeterminable size for ARRAY variable '%s'; must be INT",
              node.name()));
      return;
    }
    if (arraySizeExpr.varType() != VarType.INT) {
      errors.add(
          new TypeException(
              arraySizeExpr.position(),
              "Size of ARRAY variable '%s' must be INT; was %s",
              node.name(),
              arraySizeExpr.varType()));
      return;
    }
    if (arraySizeExpr.isConstant()) {
      ConstNode<Integer> size = (ConstNode<Integer>) arraySizeExpr;
      if (size.value() < 0) {
        // Peephole optimization
        errors.add(
            new D2RuntimeException(
                String.format(
                    "Size of ARRAY variable '%s' must be non-negative; was %d",
                    node.name(), size.value()),
                arraySizeExpr.position(),
                "Invalid value"));
        return;
      }

      node.arrayType().setKnownLength(size.value());
    }

    // declaring the array actually assigns it.
    symbolTable.assign(node.name(), node.varType());
  }

  @Override
  public void visit(RecordDeclarationNode node) {
    RecordSymbol sym = symbolTable.getRecursive(node.baseName(), RecordSymbol.class);
    if (sym == null) {
      // RecordGatherer should have already added this symbol
      throw new IllegalStateException("Cannot find record " + node.name());
    }

    // If we got this far, we know that the record doesn't have duplicate fields, or
    // invalid field types. Now we have to make sure any record fields are valid.
    for (DeclarationNode field : node.fields()) {
      VarType fieldType = field.varType();
      if (fieldType.isRecord()) {
        // field that is a record.
        // Make sure it exists.
        RecordReferenceType rrt = (RecordReferenceType) fieldType;
        String recordTypeName = rrt.name();
        RecordSymbol putativeRecordSymbol =
            symbolTable.getRecursive(recordTypeName, RecordSymbol.class);
        if (putativeRecordSymbol == null) {
          errors.add(
              new TypeException(
                  field.position(),
                  "Field '%s' of RECORD type %s declared as unknown RECORD type %s",
                  field.name(),
                  node.name(),
                  recordTypeName));
        }
      }
    }
    // TODO: Make sure all type variables are used.
  }

  @Override
  public void visit(ExternProcedureNode node) {
    // make sure args all have a type
    for (Parameter param : node.parameters()) {
      VarType type = param.varType();
      validatePossibleRecordType(param.name(), type, node.position());
      if (type.isUnknown()) {
        errors.add(
            new TypeException(
                node.position(),
                "Could not determine type of parameter '%s' of EXTERN PROC '%s'",
                param.name(),
                node.name()));
      }
    }
  }

  @Override
  public void visit(BlockNode node) {
    BlockSymbol blockSymbol = symbolTable.enterBlock(node);
    symbolTable = blockSymbol.symTab();
    super.visit(node);
    symbolTable = symbolTable.parent();
  }

  /**
   * Type-checks a procedure declaration: resolves or registers its {@link ProcSymbol}, enters its
   * local symbol table scope, validates parameters (including generic/record bindings), checks the
   * procedure body, and verifies return paths and return type.
   */
  @Override
  public void visit(ProcedureNode node) {
    // Top-level procedures are pre-declared by RecordGatherer; nested procedures are declared here.
    Symbol sym = symbolTable.get(node.name());
    boolean innerProc = sym == null;
    ProcSymbol procSymbol = null;
    if (sym == null) {
      // TODO: write a test for this block
      // nested proc; spawn symbol table & assign to the node.
      procSymbol = symbolTable.declareProc(node);
    } else if (sym.varType() != VarType.PROC) {
      // TODO: write a test for this block
      errors.add(
          new TypeException(
              node.position(),
              "Cannot define PROC '%s' with the same name as a global",
              node.name()));
    } else {
      procSymbol = (ProcSymbol) sym;
    }

    // Push current procedure onto a stack, for symbol table AND return value checking.
    procedures.push(procSymbol);
    // Enter the proc's local symbol table scope.
    symbolTable = procSymbol.symTab();
    if (node.returnType() != VarType.VOID) {
      needsReturn.add(procSymbol);
    }

    // Add all parameters to local symbol table (top-level procs already declared params).
    if (innerProc) {
      int i = 0;
      for (Parameter param : node.parameters()) {
        procSymbol.declareParam(param.name(), param.varType(), i++);
      }
    }

    // Validate all parameter types, binding any generic record references (e.g., r<U>).
    for (Parameter param : node.parameters()) {
      VarType type = symbolTable.get(param.name()).varType();
      validatePossibleRecordType(param.name(), type, node.position());
      if (type.isUnknown()) {
        errors.add(
            new TypeException(
                node.position(),
                "Could not determine type of parameter '%s' of PROC '%s'",
                param.name(),
                node.name()));
      }
    }

    // Process the statements in the procedure body.
    node.block().accept(this);

    // Make sure that all codepaths return a value and validate any record return type.
    if (node.returnType() != VarType.VOID) {
      if (needsReturn.contains(procSymbol) || !checkAllPathsHaveReturn(node)) {
        errors.add(
            new TypeException(
                node.position(), "Not all codepaths end with RETURN for PROC '%s'", node.name()));
      }
      validatePossibleRecordType("return type", node.returnType(), node.position());
    }
    // Restore enclosing procedure stack and parent symbol table scope.
    procedures.pop();
    symbolTable = symbolTable.parent();
  }

  private boolean checkAllPathsHaveReturn(ProcedureNode node) {
    return checkAllPathsHaveReturn(node.block());
  }

  private boolean checkAllPathsHaveReturn(BlockNode node) {
    /**
     *
     *
     * <pre>
     * If there's a top-level "return" in this block, return true
     * Else for each statement in the block:
     *    If it's an "ifNode":
     *      Ok = true
     *      For each "case": ok = ok & check "case" block
     *      If "else" exists, ok = ok & check "else" block
     *      if no "else", ok = false
     *      if ok == true return true
     * return false
     * </pre>
     */
    for (StatementNode stmt : node.statements()) {
      if (stmt instanceof ReturnNode || stmt instanceof ExitNode) {
        return true;
      }
    }

    for (StatementNode stmt : node.statements()) {
      if (stmt instanceof IfNode ifNode) {
        // for each 'if':
        boolean ok = true;
        for (Case ifCase : ifNode.cases()) {
          // make sure all the "case" arms have a return
          ok &= checkAllPathsHaveReturn(ifCase.block());
        }
        Optional<BlockNode> elseBlock = ifNode.elseBlock();
        // It's annoying to use optiona.ifPresent because the "ok" is not effectively final.
        if (elseBlock.isPresent()) {
          // make sure the "else" has a return
          ok &= checkAllPathsHaveReturn(elseBlock.get());
        } else {
          // no "else" - no good.
          ok = false;
        }
        if (ok) {
          // all arms of the "if" had a "return"
          return true;
        }
      }
    }

    return false;
  }

  @Override
  public void visit(ReturnNode node) {
    ProcSymbol proc = procedures.peek();
    needsReturn.remove(proc);
    VarType declaredReturnType = proc.returnType();
    if (node.expr().isPresent()) {
      ExprNode expr = node.expr().get();
      expr.accept(this);
      if (expr.varType().isUnknown()) {
        errors.add(
            new TypeException(
                node.position(), "Indeterminable type for RETURN statement: %s", node));
        return;
      }
      node.setVarType(expr.varType());
      if (declaredReturnType.equals(VarType.VOID)) {
        errors.add(
            new TypeException(
                node.position(),
                "PROC '%s' declared to return %s; cannot return a value",
                proc.name(),
                declaredReturnType));
        return;
      }
    }
    VarType actualReturnType = node.varType();
    if (actualReturnType.isUnknown()) {
      // TODO: write a test for this block
      errors.add(
          new TypeException(node.position(), "Indeterminable type for RETURN statement: %s", node));
      return;
    }
    if (!declaredReturnType.compatibleWith(actualReturnType)) {
      errors.add(
          new TypeException(
              node.position(),
              "PROC '%s' declared to return %s but return statement was of type %s",
              proc.name(),
              declaredReturnType,
              actualReturnType));
    }
  }

  @Override
  public void visit(ExitNode node) {
    if (node.exitMessage().isPresent()) {
      ExprNode message = node.exitMessage().get();
      message.accept(this);
      VarType actualMessageType = message.varType();
      if (actualMessageType.isUnknown()) {
        // TODO: write a test for this block
        errors.add(
            new TypeException(
                node.position(), "Indeterminable type for EXIT message: %s", message));
        return;
      }
      if (message.varType() != VarType.STRING) {
        errors.add(
            new TypeException(
                message.position(),
                "Cannot use %s expression as EXIT message; must be STRING",
                message.varType()));
      }
    }
    if (!procedures.isEmpty()) {
      // TODO: write a test for this block
      ProcSymbol proc = procedures.peek();
      if (proc != null) {
        needsReturn.remove(proc);
      }
    }
  }

  @Override
  public void visit(IncDecNode node) {
    // make sure variable is a byte, int, long.
    Symbol symbol = symbolTable.getRecursive(node.name());
    if (symbol == null || symbol.varType().isUnknown() || !symbol.isAssigned()) {
      // cannot do this, we do not know what type it is.
      errors.add(
          new TypeException(
              node.position(),
              "Cannot %screment '%s'; type is unknown",
              node.isIncrement() ? "in" : "de",
              node.name()));
      return;
    }
    VarType type = symbol.varType();

    if (!VarType.INTEGRAL_TYPES.contains(type)) {
      // It was already in the symbol table, but not aintegral
      errors.add(
          new TypeException(
              node.position(),
              "Cannot %screment variable '%s'; already declared as %s",
              node.isIncrement() ? "in" : "de",
              node.name(),
              type));
      return;
    }
    node.setVarType(type);
  }

  private class LValueNodeVisitor implements LValueNode.Visitor {
    private final LValueNode lvalue;
    private final Node rhs;

    private LValueNodeVisitor(LValueNode lvalue, Node rhs) {
      this.lvalue = lvalue;
      this.rhs = rhs;
    }

    @Override
    public void visit(FieldSetNode fsn) {
      // Get the record from the symbol table.
      Symbol variableSymbol = symbolTable.getRecursive(fsn.variableName());
      if (variableSymbol == null) {
        // TODO: write a test for this block
        errors.add(
            new TypeException(
                lvalue.position(),
                "Cannot set field of variable '%s'; not a known RECORD",
                lvalue.name()));
        return;
      }

      VarType varType = variableSymbol.varType();
      if (!varType.isRecord()) {
        // TODO: write a test for this block
        errors.add(
            new TypeException(
                lvalue.position(),
                "Cannot set field of variable '%s' of type %s; not a known RECORD",
                lvalue.name(),
                varType));
        return;
      }

      RecordReferenceType rrt = (RecordReferenceType) varType;
      // Look up by full-qualified name.
      RecordSymbol recordSymbol = symbolTable.getRecursive(rrt.fqName(), RecordSymbol.class);
      if (recordSymbol == null) {
        // this should never happen because the varType.isRecord, above, should have caught
        // it.
        // TODO: write a test for this block
        errors.add(
            new TypeException(
                fsn.position(),
                "Cannot set field of variable '%s' of type %s; not a known RECORD",
                lvalue.name(),
                varType));
        return;
      }

      // make sure string after the dot is a field in record
      String fieldName = fsn.fieldName();
      VarType fieldType = recordSymbol.fieldType(fieldName);
      if (fieldType == VarType.UNKNOWN) {
        // TODO: write a test for this block
        errors.add(
            new TypeException(
                fsn.position(),
                "Cannot set unknown field %s of RECORD type %s",
                fieldName,
                recordSymbol.name()));
        return;
      } else if (!fieldType.compatibleWith(rhs.varType())) {
        errors.add(
            new TypeException(
                lvalue.position(),
                "Field %s of RECORD type %s declared as %s but expression is %s",
                fieldName,
                recordSymbol.name(),
                fieldType,
                rhs.varType()));
      }
      lvalue.setVarType(fieldType);
    }

    @Override
    public void visit(VariableSetNode node) {
      // simple this=that
      Symbol symbol = symbolTable.getRecursive(lvalue.name());
      if (symbol == null) {
        // Brand new symbol in all scopes. Assign in current scope.
        symbolTable.assign(lvalue.name(), rhs.varType());
      } else {
        // Already known in some scope. Update.
        if (symbol.varType().isUnknown()) {
          symbol.setVarType(rhs.varType());
        } else if (!symbol.varType().compatibleWith(rhs.varType())) {
          // It was already in the symbol table. Possible that it's wrong.
          errors.add(
              new TypeException(
                  lvalue.position(),
                  "Cannot convert variable '%s' from declared type %s to %s",
                  lvalue.name(),
                  symbol.varType(),
                  rhs.varType()));
          return;
        }

        // TODO(#38): if arrays, the # of dimensions must match.

        symbol.setAssigned();
      }

      lvalue.setVarType(rhs.varType());
    }

    @Override
    public void visit(ArraySetNode asn) {
      // 1. lhs must be known array
      String variableName = asn.variableName();
      Symbol symbol = symbolTable.getRecursive(variableName);
      if (symbol == null) {
        // this should never happen?
        errors.add(
            new TypeException(
                lvalue.position(), "Unknown variable '%s' used as ARRAY", variableName));
        return;
      }
      if (!symbol.varType().isArray()) {
        errors.add(
            new TypeException(
                lvalue.position(),
                "Variable '%s' used as ARRAY; was %s",
                variableName,
                symbol.varType()));
        return;
      }
      asn.setVarType(symbol.varType());

      // 2. index must be int
      ExprNode indexNode = asn.indexNode();
      indexNode.accept(StaticChecker.this);
      VarType indexType = indexNode.varType();
      if (indexType != VarType.INT) {
        errors.add(
            new TypeException(indexNode.position(), "ARRAY index must be INT; was %s", indexType));
        return;
      }
      if (indexNode.isConstant()) {
        ConstNode<Integer> index = (ConstNode<Integer>) indexNode;
        if (index.value() < 0) {
          errors.add(
              new TypeException(
                  indexNode.position(), "ARRAY index must be non-negative; was %d", index.value()));
        }
      }

      ArrayType arrayType = (ArrayType) symbol.varType();

      if (rhs.varType().isUnknown()) {
        // should we infer it?
      }
      // 3. rhs must match lhs
      if (!arrayType.baseType().compatibleWith(rhs.varType())) {
        errors.add(
            new TypeException(
                lvalue.position(),
                "Variable '%s' declared as ARRAY of %s but expression resolved to %s",
                variableName,
                arrayType.baseType(),
                rhs.varType()));
      }
    }
  }
}
