package assembler;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import architecture.Architecture;

public class testAssembler {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/*
	 * Codes of this architecture (position in Architecture.commandsList)
	 *  0 addRegReg   add  %rA %rB
	 *  1 addMemReg   add  var %rB
	 *  2 addRegMem   add  %rA var
	 *  3 addImmReg   add  imm %rB
	 *  4 subRegReg   sub  %rA %rB
	 *  5 subMemReg   sub  var %rB
	 *  6 moveMemReg  move var %rB
	 *  7 moveRegMem  move %rA var
	 *  8 moveRegReg  move %rA %rB
	 *  9 moveImmReg  move imm %rB
	 * 10 inc         inc  %r
	 * 11 jmp         jmp  label
	 * 12 jnn         jnn  label
	 * 13 jz          jz   label
	 * 14 jeq         jeq  %rA %rB label
	 * 15 jlw         jlw  %rA %rB label
	 * 16 call        call label
	 * 17 ret         ret
	 */

	/** assembles the given source lines and returns the object program */
	private ArrayList<String> assemble(String... source) {
		Assembler ass = new Assembler();
		ass.setLines(new ArrayList<>(Arrays.asList(source)));
		ass.parse();
		return ass.getObjProgram();
	}

	private List<String> obj(String... words) {
		return Arrays.asList(words);
	}

	@Test
	public void testProccessCommandAdd() {
		assertEquals(obj("0", "%REG0", "%REG1"), assemble("add %REG0 %REG1"));
		assertEquals(obj("1", "&x", "%REG1"), assemble("add x %REG1"));
		assertEquals(obj("2", "%REG1", "&x"), assemble("add %REG1 x"));
		assertEquals(obj("3", "5", "%REG1"), assemble("add 5 %REG1"));
		assertEquals(obj("3", "-5", "%REG1"), assemble("add -5 %REG1"));
	}

	@Test
	public void testProccessCommandSub() {
		assertEquals(obj("4", "%REG0", "%REG1"), assemble("sub %REG0 %REG1"));
		assertEquals(obj("5", "&x", "%REG1"), assemble("sub x %REG1"));
	}

	@Test
	public void testProccessCommandMove() {
		assertEquals(obj("6", "&x", "%REG0"), assemble("move x %REG0"));
		assertEquals(obj("7", "%REG0", "&x"), assemble("move %REG0 x"));
		assertEquals(obj("8", "%REG0", "%REG3"), assemble("move %REG0 %REG3"));
		assertEquals(obj("9", "7", "%REG0"), assemble("move 7 %REG0"));
		assertEquals(obj("9", "-7", "%REG0"), assemble("move -7 %REG0"));
	}

	@Test
	public void testProccessCommandInc() {
		assertEquals(obj("10", "%REG2"), assemble("inc %REG2"));
	}

	@Test
	public void testProccessCommandJumps() {
		assertEquals(obj("11", "&label"), assemble("jmp label"));
		assertEquals(obj("12", "&label"), assemble("jnn label"));
		assertEquals(obj("13", "&label"), assemble("jz label"));
		assertEquals(obj("14", "%REG0", "%REG1", "&label"), assemble("jeq %REG0 %REG1 label"));
		assertEquals(obj("15", "%REG0", "%REG1", "&label"), assemble("jlw %REG0 %REG1 label"));
	}

	@Test
	public void testProccessCommandCallRet() {
		assertEquals(obj("16", "&sub1"), assemble("call sub1"));
		assertEquals(obj("17"), assemble("ret"));
	}

	@Test
	public void testProccessCommandDirectly() {
		//the same tests of the old format: calling proccessCommand with the tokens
		Assembler ass = new Assembler();
		ass.proccessCommand(new String[] {"move", "%REG0", "%REG1"});
		ass.proccessCommand(new String[] {"inc", "%REG1"});
		ass.proccessCommand(new String[] {"jmp", "label1"});
		ass.proccessCommand(new String[] {"ret"});
		assertEquals(obj("8", "%REG0", "%REG1", "10", "%REG1", "11", "&label1", "17"),
				ass.getObjProgram());
	}

	@Test
	public void testInvalidCommands() {
		Assembler ass = new Assembler();
		ArrayList<String> source = new ArrayList<>();
		source.add("add x y");      //memory + memory does not exist
		source.add("add 4 5");      //immediate + immediate does not exist
		source.add("move 4 x");     //moveImmMem is not implemented
		source.add("inc");          //missing the register
		source.add("jeq %REG0 lbl"); //missing a parameter
		source.add("foo bar");      //not a command
		ass.setLines(source);
		ass.parse();
		assertTrue(ass.getObjProgram().isEmpty());
		assertTrue(ass.getVariables().isEmpty());
	}

	@Test
	public void testBlankLinesAndExtraSpaces() {
		assertEquals(obj("8", "%REG0", "%REG1"), assemble("", "   ", "  move   %REG0\t%REG1  "));
	}

	@Test
	public void testParse() {
		Assembler ass = new Assembler();
		ArrayList<String> sourceProgram = new ArrayList<>();

		//inserting the following program
		sourceProgram.add("var1");
		sourceProgram.add("var2");
		sourceProgram.add("var3");
		sourceProgram.add("move 10 %REG0");
		sourceProgram.add("move %REG0 var3");
		sourceProgram.add("move 2 %REG0");
		sourceProgram.add("move %REG0 var2");
		sourceProgram.add("move 0 %REG0");
		sourceProgram.add("move %REG0 var1");
		sourceProgram.add("label:");
		sourceProgram.add("move var1 %REG0");
		sourceProgram.add("add var2 %REG0");
		sourceProgram.add("move %REG0 var1");
		sourceProgram.add("sub var3 %REG0");
		sourceProgram.add("jnn label");

		ass.setLines(sourceProgram);
		ass.parse();

		List<String> expected = obj(
			"9", "10", "%REG0",
			"7", "%REG0", "&var3",
			"9", "2", "%REG0",
			"7", "%REG0", "&var2",
			"9", "0", "%REG0",
			"7", "%REG0", "&var1",
			// label: position 18
			"6", "&var1", "%REG0",
			"1", "&var2", "%REG0",
			"7", "%REG0", "&var1",
			"5", "&var3", "%REG0",
			"12", "&label");
		assertEquals(expected, ass.getObjProgram());

		//the label points to the command just after it (position 18)
		assertEquals(1, ass.getLabels().size());
		assertEquals("label", ass.getLabels().get(0));
		assertEquals(1, ass.getLabelsAddresses().size());
		assertEquals(18, (int) ass.getLabelsAddresses().get(0));

		//variables
		assertEquals(3, ass.getVariables().size());
		assertEquals("var1", ass.getVariables().get(0));
		assertEquals("var2", ass.getVariables().get(1));
		assertEquals("var3", ass.getVariables().get(2));
	}

	@Test
	public void testReplaceVariable() {

		Assembler ass = new Assembler();
		ArrayList<String> sampleexec = new ArrayList<>();

		//creating a fictional exec program with some variables
		sampleexec.add("9");
		sampleexec.add("&var1"); //var1 in the position 1
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("&var2"); //var2 in the position 5
		sampleexec.add("9");
		sampleexec.add("&var1"); //var1 in the position 7
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("&var3"); //var3 in the position 10
		sampleexec.add("9");
		sampleexec.add("&var3"); //var3 in the position 12
		sampleexec.add("9");
		sampleexec.add("&var1"); //var1 in the position 14

		ass.setExecProgram(sampleexec);

		ass.replaceVariable("var1", 100);
		ass.replaceVariable("var2", 99);
		ass.replaceVariable("var3", 98);

		assertEquals("100", ass.getExecProgram().get(1));
		assertEquals("100", ass.getExecProgram().get(7));
		assertEquals("100", ass.getExecProgram().get(14));

		assertEquals("99", ass.getExecProgram().get(5));

		assertEquals("98", ass.getExecProgram().get(10));
		assertEquals("98", ass.getExecProgram().get(12));
	}

	@Test
	public void testReplaceLabels() {
		Assembler ass = new Assembler();
		ArrayList<String> sampleexec = new ArrayList<>();

		sampleexec.add("9");
		sampleexec.add("&label1"); //label1 in the position 1
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("&label2"); //label2 in the position 5
		sampleexec.add("9");
		sampleexec.add("&label1"); //label1 in the position 7
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("&label3"); //label3 in the position 10
		sampleexec.add("9");
		sampleexec.add("&label3"); //label3 in the position 12
		sampleexec.add("9");
		sampleexec.add("&label1"); //label1 in the position 14

		ass.getLabels().add("label1");
		ass.getLabels().add("label2");
		ass.getLabels().add("label3");

		ass.getLabelsAddresses().add(17);
		ass.getLabelsAddresses().add(42);
		ass.getLabelsAddresses().add(63);

		ass.setExecProgram(sampleexec);

		ass.replaceLabels();
		assertEquals("17", ass.getExecProgram().get(1));
		assertEquals("17", ass.getExecProgram().get(7));
		assertEquals("17", ass.getExecProgram().get(14));

		assertEquals("42", ass.getExecProgram().get(5));

		assertEquals("63", ass.getExecProgram().get(10));
		assertEquals("63", ass.getExecProgram().get(12));
	}

	@Test
	public void testReplaceAllVariables() {
		Assembler ass = new Assembler();
		ArrayList<String> sampleexec = new ArrayList<>();

		sampleexec.add("9");
		sampleexec.add("&var1"); //var1 in the position 1
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("&var2"); //var2 in the position 5
		sampleexec.add("9");
		sampleexec.add("&var1"); //var1 in the position 7
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("&var3"); //var3 in the position 10
		sampleexec.add("9");
		sampleexec.add("&var3"); //var3 in the position 12
		sampleexec.add("9");
		sampleexec.add("&var1"); //var1 in the position 14

		ass.setExecProgram(sampleexec);

		ass.getVariables().add("var1");
		ass.getVariables().add("var2");
		ass.getVariables().add("var3");

		//in this architecture, the memory size is 128
		//so, var1 must be replaced by 127, var2 by 126 and var3 by 125
		ass.replaceAllVariables();
		assertEquals("127", ass.getExecProgram().get(1));
		assertEquals("127", ass.getExecProgram().get(7));
		assertEquals("127", ass.getExecProgram().get(14));

		assertEquals("126", ass.getExecProgram().get(5));

		assertEquals("125", ass.getExecProgram().get(10));
		assertEquals("125", ass.getExecProgram().get(12));
	}

	@Test
	public void testReplaceRegisters() {

		Assembler ass = new Assembler();
		ArrayList<String> sampleexec = new ArrayList<>();

		sampleexec.add("9");
		sampleexec.add("%REG1"); //REG1 in the position 1
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("%PC");   //PC is in position 4
		sampleexec.add("9");
		sampleexec.add("%REG0"); //REG0 is in position 6
		sampleexec.add("9");
		sampleexec.add("9");
		sampleexec.add("%IR");   //IR in the position 9
		sampleexec.add("9");
		sampleexec.add("%REG0"); //REG0 in the position 11
		sampleexec.add("9");
		sampleexec.add("%REG3"); //REG3 in the position 13

		ass.setExecProgram(sampleexec);

		//the ids are the positions in Architecture.registerList:
		//REG0=0, REG1=1, REG2=2, REG3=3, PC=4, IR=5
		ass.replaceRegisters();

		assertEquals("0", ass.getExecProgram().get(6));
		assertEquals("0", ass.getExecProgram().get(11));

		assertEquals("1", ass.getExecProgram().get(1));

		assertEquals("3", ass.getExecProgram().get(13));

		assertEquals("4", ass.getExecProgram().get(4));

		assertEquals("5", ass.getExecProgram().get(9));
	}

	@Test
	public void testCheckLabels() {
		Assembler ass = new Assembler();

		ass.getObjProgram().add("9");
		ass.getObjProgram().add("&label1");
		ass.getObjProgram().add("9");
		ass.getObjProgram().add("&label2");
		ass.getObjProgram().add("9");
		ass.getObjProgram().add("&var1");
		ass.getObjProgram().add("9");
		ass.getObjProgram().add("&label3");
		ass.getObjProgram().add("9");
		ass.getObjProgram().add("&var2");
		ass.getObjProgram().add("9");
		ass.getObjProgram().add("&var3");

		//case 1: some labels are not found
		ass.getLabels().add("label1");
		ass.getLabels().add("label2");
		//label 3 is missing
		ass.getVariables().add("var1");
		ass.getVariables().add("var2");
		ass.getVariables().add("var3");
		assertFalse(ass.checkLabels());

		//case 2: some variables are not found
		ass.getLabels().clear();
		ass.getVariables().clear();
		ass.getLabels().add("label1");
		ass.getLabels().add("label2");
		ass.getLabels().add("label3");
		ass.getVariables().add("var1");
		ass.getVariables().add("var2");
		//var3 is missing
		assertFalse(ass.checkLabels());

		//case 3: all variables and labels are found
		ass.getLabels().clear();
		ass.getVariables().clear();
		ass.getLabels().add("label1");
		ass.getLabels().add("label2");
		ass.getLabels().add("label3");
		ass.getVariables().add("var1");
		ass.getVariables().add("var2");
		ass.getVariables().add("var3");
		assertTrue(ass.checkLabels());
	}

	/** .dsf -> .dxf : conferindo o executavel gerado */
	@Test
	public void testMakeExecutable() throws IOException {
		String base = new File(tmp.getRoot(), "prog").getAbsolutePath();
		Files.write(new File(base + ".dsf").toPath(), loopProgram());

		Assembler ass = new Assembler();
		ass.read(base);
		ass.parse();
		ass.makeExecutable(base);

		List<String> expected = obj(
			"9", "0", "0",       // move 0 %REG0
			"9", "5", "1",       // move 5 %REG1
			"9", "1", "2",       // move 1 %REG2
			"0", "1", "0",       // laco(9): add %REG1 %REG0
			"4", "2", "1",       // sub %REG2 %REG1
			"13", "19",          // jz fim
			"11", "9",           // jmp laco
			"7", "0", "127");    // fim(19): move %REG0 total

		assertEquals(expected, ass.getExecProgram());

		List<String> file = Files.readAllLines(new File(base + ".dxf").toPath());
		assertEquals("-1", file.get(file.size() - 1));
		assertEquals(expected.size() + 1, file.size());
	}

	/** .dsf -> .dxf -> executando na arquitetura */
	@Test
	public void testEndToEnd() throws IOException {
		String base = new File(tmp.getRoot(), "prog").getAbsolutePath();
		Files.write(new File(base + ".dsf").toPath(), loopProgram());

		Assembler ass = new Assembler();
		ass.read(base);
		ass.parse();
		ass.makeExecutable(base);

		Architecture arch = new Architecture();
		arch.readExec(base);
		arch.controlUnitEexec();

		//total is the first variable: address 127. 5+4+3+2+1 = 15
		arch.getExtbus1().put(127);
		arch.getMemory().read();
		assertEquals(15, arch.getExtbus1().get());

		arch.getREG1().read();
		assertEquals(0, arch.getExtbus1().get());
	}

	/** .dsf com call/ret e variável: a pilha começa logo abaixo da variável */
	@Test
	public void testEndToEndCallRet() throws IOException {
		String base = new File(tmp.getRoot(), "progcall").getAbsolutePath();
		Files.write(new File(base + ".dsf").toPath(), Arrays.asList(
			"x",
			"move 3 %REG0",
			"call dobra",
			"move %REG0 x",
			"jmp fim",
			"dobra:",
			"add %REG0 %REG0",
			"ret",
			"fim:"));

		Assembler ass = new Assembler();
		ass.read(base);
		ass.parse();
		ass.makeExecutable(base);

		Architecture arch = new Architecture();
		arch.readExec(base);
		arch.controlUnitEexec();

		//x (endereço 127) = 3 + 3 = 6
		arch.getExtbus1().put(127);
		arch.getMemory().read();
		assertEquals(6, arch.getExtbus1().get());

		//a pilha começou em 126 (logo abaixo de x), recebeu o retorno (5) e voltou a ficar vazia
		arch.getExtbus1().put(126);
		arch.getMemory().read();
		assertEquals(5, arch.getExtbus1().get());

		arch.getStkTOP().internalRead();
		int top = arch.getIntbus2().get();
		arch.getStkBOT().internalRead();
		assertEquals(126, arch.getIntbus2().get());
		assertEquals(126, top);
	}

	/** imul picks one of the 4 formats according to the kinds of the operands */
	@Test
	public void testImulFormats() {
		Assembler ass = new Assembler();
		ass.proccessCommand(new String[] {"imul", "%REG0", "%REG1"});
		ass.proccessCommand(new String[] {"imul", "x", "%REG1"});
		ass.proccessCommand(new String[] {"imul", "%REG0", "x"});
		ass.proccessCommand(new String[] {"imul", "4", "%REG2"});
		assertEquals(obj("18", "%REG0", "%REG1",
				"19", "&x", "%REG1",
				"20", "%REG0", "&x",
				"21", "4", "%REG2"), ass.getObjProgram());
	}

	/** imul imm mem does not exist in the architecture */
	@Test
	public void testImulInvalidFormat() {
		Assembler ass = new Assembler();
		ass.proccessCommand(new String[] {"imul", "4", "x"});
		assertTrue(ass.getObjProgram().isEmpty());
	}

	/** n! with imul: .dsf -> .dxf -> executing */
	@Test
	public void testEndToEndFatorial() throws IOException {
		String base = new File(tmp.getRoot(), "fat").getAbsolutePath();
		Files.write(new File(base + ".dsf").toPath(), Arrays.asList(
			"resultado",
			"move 1 %REG0",
			"move 5 %REG1",
			"laco:",
			"imul %REG1 %REG0",
			"add -1 %REG1",
			"jz fim",
			"jmp laco",
			"fim:",
			"move %REG0 resultado"));

		Assembler ass = new Assembler();
		ass.read(base);
		ass.parse();
		ass.makeExecutable(base);

		Architecture arch = new Architecture();
		arch.readExec(base);
		arch.controlUnitEexec();

		arch.getExtbus1().put(127);
		arch.getMemory().read();
		assertEquals(120, arch.getExtbus1().get());
	}

	private List<String> loopProgram() {
		return Arrays.asList(
			"total",
			"move 0 %REG0",
			"move 5 %REG1",
			"move 1 %REG2",
			"laco:",
			"add %REG1 %REG0",
			"sub %REG2 %REG1",
			"jz fim",
			"jmp laco",
			"fim:",
			"move %REG0 total");
	}
}
