package architecture;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.junit.Test;
import components.*;

/**
 * Testes dos microprogramas, no formato do slide "Passo a passo":
 *   1. configura PC (apontando para o OPCODE) e memória/registradores
 *   2. chama o método do comando
 *   3. confere PC (próxima instrução) e os componentes afetados
 *
 * Ids dos registradores (posição em registerList): REG0=0 REG1=1 REG2=2 REG3=3
 * Flags: bit 0 = Zero, bit 1 = Negativo.
 *
 * Os helpers abaixo só usam getters de Architecture e put/get do Bus.
 * Se os nomes no seu projeto forem outros, ajuste APENAS os helpers.
 */
public class TestComandos {

    private Architecture arch;

    @Before
    public void setUp() {
        arch = new Architecture();
    }

    // ---------------- helpers ----------------

    private void setMem(int addr, int value) {
        arch.getExtbus1().put(addr);
        arch.getMemory().store();               // 1a etapa: endereço
        arch.getExtbus1().put(value);
        arch.getMemory().store();               // 2a etapa: dado
    }

    private int getMem(int addr) {
        arch.getExtbus1().put(addr);
        arch.getMemory().read();
        return arch.getExtbus1().get();
    }

    private void setReg(Register r, int value) {
        arch.getExtbus1().put(value);
        r.store();
    }

    private int getReg(Register r) {
        r.read();
        return arch.getExtbus1().get();
    }

    /** StkTOP/StkBOT só têm ligação com a intbus2: lê-se pelo lado interno. */
    private int getStk(Register r) {
        r.internalRead();
        return arch.getIntbus2().get();
    }

    private void setPC(int v) { setReg(arch.getPC(), v); }
    private int getPC()       { return getReg(arch.getPC()); }

    private void setProgram(int... words) {
        for (int i = 0; i < words.length; i++) {
            setMem(i, words[i]);
        }
    }

    private boolean zero() { return arch.getFlags().getBit(0) == 1; }
    private boolean neg()  { return arch.getFlags().getBit(1) == 1; }

    // ---------------- lista de comandos ----------------

    @Test
    public void testFillCommandsList() {
        String[] esperado = {
            "addRegReg", "addMemReg", "addRegMem", "addImmReg",
            "subRegReg", "subMemReg",
            "moveMemReg", "moveRegMem", "moveRegReg", "moveImmReg",
            "inc", "jmp", "jnn", "jz", "jeq", "jlw", "call", "ret",
            "imulRegReg", "imulMemReg", "imulRegMem", "imulImmReg"
        };
        assertEquals(esperado.length, arch.getCommandsList().size());
        for (int i = 0; i < esperado.length; i++) {
            assertEquals(esperado[i], arch.getCommandsList().get(i));
        }
    }

    // ---------------- add ----------------

    @Test
    public void testAddRegReg() {
        setProgram(0, 0, 1);                    // addRegReg %REG0 %REG1
        setReg(arch.getREG0(), 5);
        setReg(arch.getREG1(), 7);
        setPC(0);
        arch.addRegReg();
        assertEquals(12, getReg(arch.getREG1()));
        assertEquals(5, getReg(arch.getREG0()));            // origem intacta
        assertEquals(3, getPC());
        assertFalse(zero());
        assertFalse(neg());
    }

    @Test
    public void testAddRegRegFlagZero() {
        setProgram(0, 0, 1);
        setReg(arch.getREG0(), 5);
        setReg(arch.getREG1(), -5);
        setPC(0);
        arch.addRegReg();
        assertEquals(0, getReg(arch.getREG1()));
        assertTrue(zero());
        assertFalse(neg());
    }

    @Test
    public void testAddMemReg() {
        setProgram(1, 100, 2);                  // addMemReg mem[100] %REG2
        setMem(100, 30);
        setReg(arch.getREG2(), 12);
        setPC(0);
        arch.addMemReg();
        assertEquals(42, getReg(arch.getREG2()));
        assertEquals(30, getMem(100));
        assertEquals(3, getPC());
    }

    @Test
    public void testAddRegMem() {
        setProgram(2, 3, 100);                  // addRegMem %REG3 mem[100]
        setMem(100, 10);
        setReg(arch.getREG3(), 4);
        setPC(0);
        arch.addRegMem();
        assertEquals(14, getMem(100));
        assertEquals(4, getReg(arch.getREG3()));            // registrador preservado
        assertEquals(3, getPC());
    }

    @Test
    public void testAddImmReg() {
        setProgram(3, 8, 0);                    // addImmReg 8 %REG0
        setReg(arch.getREG0(), 2);
        setPC(0);
        arch.addImmReg();
        assertEquals(10, getReg(arch.getREG0()));
        assertEquals(3, getPC());
    }

    // ---------------- sub ----------------

    @Test
    public void testSubRegReg() {
        setProgram(4, 0, 1);                    // subRegReg %REG0 %REG1 : REG1 <- REG1 - REG0
        setReg(arch.getREG0(), 3);
        setReg(arch.getREG1(), 10);
        setPC(0);
        arch.subRegReg();
        assertEquals(7, getReg(arch.getREG1()));
        assertEquals(3, getReg(arch.getREG0()));
        assertEquals(3, getPC());
    }

    @Test
    public void testSubRegRegNegativo() {
        setProgram(4, 0, 1);
        setReg(arch.getREG0(), 10);
        setReg(arch.getREG1(), 3);
        setPC(0);
        arch.subRegReg();
        assertEquals(-7, getReg(arch.getREG1()));
        assertTrue(neg());
        assertFalse(zero());
    }

    @Test
    public void testSubMemReg() {
        setProgram(5, 100, 1);                  // subMemReg mem[100] %REG1 : REG1 <- mem - REG1
        setMem(100, 10);
        setReg(arch.getREG1(), 4);
        setPC(0);
        arch.subMemReg();
        assertEquals(6, getReg(arch.getREG1()));            // 10 - 4
        assertEquals(10, getMem(100));                      // memória intacta
        assertEquals(3, getPC());
        assertFalse(neg());
    }

    @Test
    public void testSubMemRegNegativo() {
        setProgram(5, 100, 1);
        setMem(100, 4);
        setReg(arch.getREG1(), 9);
        setPC(0);
        arch.subMemReg();
        assertEquals(-5, getReg(arch.getREG1()));           // 4 - 9
        assertTrue(neg());
        assertFalse(zero());
    }

    // ---------------- move ----------------

    @Test
    public void testMoveMemReg() {
        setProgram(6, 100, 1);                  // moveMemReg mem[100] %REG1
        setMem(100, 77);
        setPC(0);
        arch.moveMemReg();
        assertEquals(77, getReg(arch.getREG1()));
        assertEquals(77, getMem(100));
        assertEquals(3, getPC());
    }

    @Test
    public void testMoveRegMem() {
        setProgram(7, 2, 100);                  // moveRegMem %REG2 mem[100]
        setReg(arch.getREG2(), 55);
        setPC(0);
        arch.moveRegMem();
        assertEquals(55, getMem(100));
        assertEquals(55, getReg(arch.getREG2()));
        assertEquals(3, getPC());
    }

    @Test
    public void testMoveRegReg() {
        setProgram(8, 0, 3);                    // moveRegReg %REG0 %REG3
        setReg(arch.getREG0(), 99);
        setPC(0);
        arch.moveRegReg();
        assertEquals(99, getReg(arch.getREG3()));
        assertEquals(99, getReg(arch.getREG0()));
        assertEquals(3, getPC());
    }

    @Test
    public void testMoveImmReg() {
        setProgram(9, 42, 2);                   // moveImmReg 42 %REG2
        setPC(0);
        arch.moveImmReg();
        assertEquals(42, getReg(arch.getREG2()));
        assertEquals(3, getPC());
    }

    // ---------------- inc ----------------

    @Test
    public void testInc() {
        setProgram(10, 1);                      // inc %REG1
        setReg(arch.getREG1(), 9);
        setPC(0);
        arch.inc();
        assertEquals(10, getReg(arch.getREG1()));
        assertEquals(2, getPC());
    }

    // ---------------- desvios ----------------

    @Test
    public void testJmp() {
        setProgram(11, 50);
        setPC(0);
        arch.jmp();
        assertEquals(50, getPC());
    }

    @Test
    public void testJnnDesviaQuandoNaoNegativo() {
        setProgram(12, 50);
        arch.getFlags().setBit(1, 0);
        setPC(0);
        arch.jnn();
        assertEquals(50, getPC());
    }

    @Test
    public void testJnnNaoDesviaQuandoNegativo() {
        setProgram(12, 50);
        arch.getFlags().setBit(1, 1);
        setPC(0);
        arch.jnn();
        assertEquals(2, getPC());
    }

    @Test
    public void testJzDesviaQuandoZero() {
        setProgram(13, 50);
        arch.getFlags().setBit(0, 1);
        setPC(0);
        arch.jz();
        assertEquals(50, getPC());
    }

    @Test
    public void testJzNaoDesviaQuandoNaoZero() {
        setProgram(13, 50);
        arch.getFlags().setBit(0, 0);
        setPC(0);
        arch.jz();
        assertEquals(2, getPC());
    }

    @Test
    public void testJeqIguais() {
        setProgram(14, 0, 1, 50);               // jeq %REG0 %REG1 50
        setReg(arch.getREG0(), 6);
        setReg(arch.getREG1(), 6);
        setPC(0);
        arch.jeq();
        assertEquals(50, getPC());
    }

    @Test
    public void testJeqDiferentes() {
        setProgram(14, 0, 1, 50);
        setReg(arch.getREG0(), 6);
        setReg(arch.getREG1(), 7);
        setPC(0);
        arch.jeq();
        assertEquals(4, getPC());
    }

    @Test
    public void testJlwMenor() {
        setProgram(15, 0, 1, 50);               // jlw %REG0 %REG1 50 : desvia se REG0 < REG1
        setReg(arch.getREG0(), 3);
        setReg(arch.getREG1(), 8);
        setPC(0);
        arch.jlw();
        assertEquals(50, getPC());
    }

    @Test
    public void testJlwMaiorOuIgual() {
        setProgram(15, 0, 1, 50);
        setReg(arch.getREG0(), 8);
        setReg(arch.getREG1(), 8);
        setPC(0);
        arch.jlw();
        assertEquals(4, getPC());
    }

    // ---------------- pilha, call / ret ----------------
    // A pilha cresce para BAIXO. Sem readExec (sem variáveis) ela começa em 127:
    // call: mem[StkTOP] <- retorno; StkTOP--      ret: StkTOP++; PC <- mem[StkTOP]

    @Test
    public void testPilhaComecaVazia() {
        assertEquals(127, getStk(arch.getStkBOT()));
        assertEquals(127, getStk(arch.getStkTOP()));
    }

    @Test
    public void testCallEmpilhaERetDesempilha() {
        setProgram(16, 50);                     // call 50   (retorno = 2)
        setMem(50, 17);                         // ret
        setPC(0);

        arch.call();
        assertEquals(50, getPC());
        assertEquals(126, getStk(arch.getStkTOP()));        // recuou uma posição
        assertEquals(127, getStk(arch.getStkBOT()));        // o fundo não se move
        assertEquals(2, getMem(127));                       // endereço de retorno empilhado

        arch.ret();
        assertEquals(2, getPC());
        assertEquals(127, getStk(arch.getStkTOP()));        // voltou: pilha vazia
        assertEquals(getStk(arch.getStkBOT()), getStk(arch.getStkTOP()));
    }

    @Test
    public void testRetPreservaREG0() {
        setProgram(16, 50);
        setMem(50, 17);
        setReg(arch.getREG0(), 1234);
        setPC(0);
        arch.call();
        arch.ret();
        assertEquals(1234, getReg(arch.getREG0()));
    }

    @Test
    public void testCallPreservaREG0() {
        setProgram(16, 50);
        setReg(arch.getREG0(), 777);
        setPC(0);
        arch.call();
        assertEquals(777, getReg(arch.getREG0()));
    }

    @Test
    public void testCallAninhado() {
        setProgram(16, 10);                     // 0: call 10
        setMem(10, 16);                         // 10: call 20
        setMem(11, 20);
        setMem(20, 17);                         // ret
        setPC(0);
        arch.call();                            // -> 10, empilha 2 em mem[127]
        arch.call();                            // -> 20, empilha 12 em mem[126]
        assertEquals(20, getPC());
        assertEquals(125, getStk(arch.getStkTOP()));
        assertEquals(2, getMem(127));
        assertEquals(12, getMem(126));
        arch.ret();
        assertEquals(12, getPC());
        arch.ret();
        assertEquals(2, getPC());
        assertEquals(127, getStk(arch.getStkTOP()));
    }

    // ---------------- readExec: posição inicial da pilha ----------------

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** grava um .dxf com os números dados e o carrega na arquitetura */
    private void loadExec(int... words) throws IOException {
        String base = new File(tmp.getRoot(), "prog").getAbsolutePath();
        List<String> lines = new ArrayList<>();
        for (int w : words) {
            lines.add(Integer.toString(w));
        }
        Files.write(new File(base + ".dxf").toPath(), lines);
        arch.readExec(base);
    }

    @Test
    public void testReadExecPilhaAbaixoDasVariaveis() throws IOException {
        // move 1 %REG0 ; move %REG0 var(127) ; move %REG0 var(126) ; fim
        loadExec(9, 1, 0,  7, 0, 127,  7, 0, 126,  -1);
        assertEquals(125, getStk(arch.getStkBOT()));        // logo abaixo da última variável
        assertEquals(125, getStk(arch.getStkTOP()));        // pilha vazia
        assertEquals(9, getMem(0));                         // o programa foi carregado
        assertEquals(126, getMem(8));
    }

    @Test
    public void testReadExecSemVariaveis() throws IOException {
        // move 5 %REG0 ; jmp 0 ; fim
        loadExec(9, 5, 0,  11, 0,  -1);
        assertEquals(127, getStk(arch.getStkBOT()));
        assertEquals(127, getStk(arch.getStkTOP()));
    }

    @Test
    public void testReadExecNaoConfundeConstantesComEnderecos() throws IOException {
        // o imediato 100, os ids 0 e 1 e o endereço de desvio 3 NÃO são variáveis
        loadExec(9, 100, 0,  8, 0, 1,  11, 3,  16, 3,  -1);
        assertEquals(127, getStk(arch.getStkBOT()));
    }

    @Test
    public void testReadExecUsaOMenorEnderecoDeVariavel() throws IOException {
        // addMemReg 120 %REG0 ; subMemReg 125 %REG1 ; addRegMem %REG0 122 ; fim
        loadExec(1, 120, 0,  5, 125, 1,  2, 0, 122,  -1);
        assertEquals(119, getStk(arch.getStkBOT()));
    }

    // ---------------- imul (microprograma na memória reservada) ----------------

    private void runProgram(int... words) {
        setProgram(words);
        arch.controlUnitEexec();
    }

    @Test
    public void testImulRegReg() {
        runProgram(
            9, 6, 0,         // REG0 = 6
            9, 7, 1,         // REG1 = 7
            9, 11, 2,        // REG2 = 11  (deve ser preservado)
            9, 22, 3,        // REG3 = 22  (deve ser preservado)
            18, 0, 1,        // imulRegReg %REG0 %REG1
            -1);
        assertEquals(42, getReg(arch.getREG1()));
        assertEquals(6, getReg(arch.getREG0()));
        assertEquals(11, getReg(arch.getREG2()));
        assertEquals(22, getReg(arch.getREG3()));
        assertFalse(zero());
        assertFalse(neg());
    }

    @Test
    public void testImulSinais() {
        int[][] casos = {{-3, 4, -12}, {3, -4, -12}, {-3, -4, 12}, {0, 9, 0}, {9, 0, 0}, {1, 1, 1}};
        for (int[] c : casos) {
            arch = new Architecture();
            runProgram(
                9, c[0], 0,
                9, c[1], 1,
                18, 0, 1,    // imulRegReg %REG0 %REG1
                -1);
            assertEquals(c[0] + " * " + c[1], c[2], getReg(arch.getREG1()));
            assertEquals(c[0], getReg(arch.getREG0()));
            assertEquals(c[2] == 0, zero());
            assertEquals(c[2] < 0, neg());
        }
    }

    @Test
    public void testImulMesmoRegistrador() {
        runProgram(
            9, 5, 2,
            18, 2, 2,        // imulRegReg %REG2 %REG2
            -1);
        assertEquals(25, getReg(arch.getREG2()));
    }

    @Test
    public void testImulMemReg() {
        setMem(100, 8);
        runProgram(
            9, 5, 0,
            9, 99, 3,
            19, 100, 0,      // imulMemReg 100 %REG0 : REG0 = mem[100] * REG0
            -1);
        assertEquals(40, getReg(arch.getREG0()));
        assertEquals(8, getMem(100));
        assertEquals(99, getReg(arch.getREG3()));
    }

    @Test
    public void testImulRegMem() {
        setMem(100, -6);
        runProgram(
            9, 7, 1,
            9, 3, 0,
            20, 1, 100,      // imulRegMem %REG1 100 : mem[100] = REG1 * mem[100]
            -1);
        assertEquals(-42, getMem(100));
        assertEquals(7, getReg(arch.getREG1()));
        assertEquals(3, getReg(arch.getREG0()));
        assertTrue(neg());
    }

    @Test
    public void testImulImmReg() {
        runProgram(
            9, 9, 2,
            21, 4, 2,        // imulImmReg 4 %REG2
            -1);
        assertEquals(36, getReg(arch.getREG2()));
    }

    @Test
    public void testImulGuardaERestauraRegistradoresNaMemoriaReservada() {
        runProgram(
            9, 1, 0,
            9, 2, 1,
            9, 3, 2,
            9, 4, 3,
            21, 5, 3,        // imulImmReg 5 %REG3
            -1);
        // 128..131 = cópia de REG0..REG3 salva antes do imul
        assertEquals(1, getMem(128));
        assertEquals(2, getMem(129));
        assertEquals(3, getMem(130));
        assertEquals(4, getMem(131));
        // depois do imul, REG0..REG2 intactos e REG3 com o resultado
        assertEquals(1, getReg(arch.getREG0()));
        assertEquals(2, getReg(arch.getREG1()));
        assertEquals(3, getReg(arch.getREG2()));
        assertEquals(20, getReg(arch.getREG3()));
    }

    @Test
    public void testImulNaoDisturbaVariaveisNemOProgramaSeguinte() {
        setMem(127, 77);
        runProgram(
            9, 3, 0,
            21, 3, 0,        // REG0 = 9
            1, 127, 0,       // addMemReg 127 %REG0 : REG0 = 77 + 9
            -1);
        assertEquals(86, getReg(arch.getREG0()));
        assertEquals(77, getMem(127));
    }

    @Test
    public void testImulDentroDeSubrotina() {
        // 0: call 6 ; 2: -1 ... a sub-rotina multiplica e volta pela pilha
        runProgram(
            9, 6, 0,         // 0
            16, 8,           // 3: call 8
            -1,              // 5
            -1, -1,          // 6,7 (nunca executam)
            21, 7, 0,        // 8: imulImmReg 7 %REG0
            17);             // 11: ret
        assertEquals(42, getReg(arch.getREG0()));
        assertEquals(127, getStk(arch.getStkTOP()));
    }

    @Test
    public void testImulFatorial() {
        // REG1 = 5 (n) ; REG0 = 1 (acumulador)
        // laco(6): imulRegReg %REG1 %REG0 ; add -1 %REG1 ; jz fim ; jmp laco
        runProgram(
            9, 1, 0,         // 0
            9, 5, 1,         // 3
            18, 1, 0,        // 6: REG0 = REG1 * REG0
            3, -1, 1,        // 9: REG1--
            13, 18,          // 12: jz 18
            11, 6,           // 14: jmp 6
            -1,              // 16
            -1,              // 17
            -1);             // 18: fim
        assertEquals(120, getReg(arch.getREG0()));
        assertEquals(0, getReg(arch.getREG1()));
    }

    // ---------------- programa completo (fetch/decode/execute) ----------------

    @Test
    public void testProgramaCompleto() {
        // moveImmReg 3 %REG0 ; moveImmReg 4 %REG1 ; addRegReg %REG0 %REG1 ;
        // moveRegMem %REG1 100 ; fim(-1)
        setProgram(
            9, 3, 0,
            9, 4, 1,
            0, 0, 1,
            7, 1, 100,
            -1);
        arch.controlUnitEexec();
        assertEquals(7, getMem(100));
        assertEquals(7, getReg(arch.getREG1()));
    }

    @Test
    public void testProgramaComLaco() {
        // REG0 = 0 ; REG1 = 5 ; REG2 = 1
        // laco(6): addRegReg %REG1 %REG0 ; subRegReg %REG2 %REG1 ; jnn... (REG1 vai 5..0)
        // Soma 5+4+3+2+1 = 15 e para quando REG1 chega a zero (jz sai do laço).
        setProgram(
            9, 0, 0,        // 0: moveImmReg 0 %REG0
            9, 5, 1,        // 3: moveImmReg 5 %REG1
            9, 1, 2,        // 6: moveImmReg 1 %REG2
            0, 1, 0,        // 9: addRegReg %REG1 %REG0   (REG0 += REG1)
            4, 2, 1,        // 12: subRegReg %REG2 %REG1  (REG1 -= 1)
            13, 20,         // 15: jz 20  (REG1 == 0 -> fim)
            11, 9,          // 17: jmp 9
            -1,             // 19 (nunca executa)
            -1);            // 20: fim
        arch.controlUnitEexec();
        assertEquals(15, getReg(arch.getREG0()));
        assertEquals(0, getReg(arch.getREG1()));
    }
}
