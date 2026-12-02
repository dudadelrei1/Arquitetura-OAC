# Simulador de Arquitetura (Cuca 2.0) em Java

Simulador de uma arquitetura microprogramada (disciplina OAC, UESC). O projeto tem:

- **Architecture**: a CPU simulada, com 22 comandos microprogramados e o ciclo busca → decodificação → execução.
- **Assembler**: lê um programa em assembly (`.dsf`) e gera o executável (`.dxf`).
- **Testes JUnit** dos comandos e do Assembler.
- **Programas de exemplo** (`.dsf`).

## Estrutura de pastas

```
S_Architecture/
├── lib/                      junit-4.13.2.jar e hamcrest-core-1.3.jar
├── bin/                      arquivos .class (gerados pelo javac)
└── src/
    ├── components/           Bus, Memory, Ula, Demux, Register (fornecidos; não modificar)
    ├── architecture/         Architecture.java, TestComandos.java
    ├── assembler/            Assembler.java, testAssembler.java
    └── *.dsf                 programas de exemplo (e os .dxf gerados)
```

Os nomes das pastas dentro de `src` precisam ser iguais aos `package` dos arquivos
(`components`, `architecture`, `assembler`). Todos os comandos abaixo são executados
**dentro da pasta `src`**.

## Requisitos

- JDK 11 ou superior (`java -version` e `javac -version`).
- Os dois jars do JUnit 4 dentro de `lib/` (só são necessários para os testes).

## 1. Compilar

PowerShell (Windows):

```powershell
mkdir ..\bin
javac -cp "..\lib\*" -d ..\bin (Get-ChildItem components,architecture,assembler -Filter *.java).FullName
```

Linux/macOS:

```bash
mkdir -p ../bin
javac -cp "../lib/*" -d ../bin components/*.java architecture/*.java assembler/*.java
```

Compile de novo sempre que alterar algum `.java`. Se algo estranho acontecer, apague o
conteúdo de `bin/` e compile outra vez.

## 2. Montar e executar um programa

Os dois comandos recebem o **nome do arquivo sem extensão**, relativo à pasta onde você está.

```powershell
# 1) .dsf -> .dxf
java -cp "..\bin;..\lib\*" assembler.Assembler fatorial

# 2) executa o .dxf na arquitetura
java -cp "..\bin;..\lib\*" architecture.Architecture fatorial
```

(Em Linux/macOS troque o `;` por `:` e `\` por `/`.)

Na saída aparecem os registradores a cada passo e, no final, as variáveis na forma
`endereço = valor`. Sem argumento, o `Architecture` procura `program.dxf`.

### Programas de exemplo

| Programa | O que faz | Resultado esperado |
|---|---|---|
| `fibonacci` | 10º termo de Fibonacci | `127 = 55` |
| `fatorial` | 6! com `imul` em laço | `127 = 720` |
| `multiplicacao` | 6 × 7 com somas, via `call`/`ret` | `127 = 42` |
| `maior` | maior entre 12 e 30 | `127 = 30` |
| `imul` | 7 × 8 com `imul` | `127 = 56` |
| `pilha` | `call` aninhado (usa StkTOP/StkBOT) | `127 = 1111` |

Para rodar todos de uma vez:

```powershell
foreach ($p in "fibonacci","fatorial","multiplicacao","maior","imul","pilha") {
  Write-Host "=== $p"
  java -cp "..\bin;..\lib\*" assembler.Assembler $p
  java -cp "..\bin;..\lib\*" architecture.Architecture $p | Select-Object -Last 3
}
```

## 3. Rodar os testes

```powershell
java -cp "..\bin;..\lib\*" org.junit.runner.JUnitCore architecture.TestComandos assembler.testAssembler
```

Saída esperada: `OK (66 tests)`.

## Linguagem assembly (`.dsf`)

- Uma instrução por linha. **Não há comentários.**
- `nome:` define um rótulo (endereço da próxima instrução).
- Uma linha com uma única palavra que não é comando declara uma **variável**.
  As variáveis ficam no fim da memória (127, 126, ...), na ordem de declaração.
- Registradores: `%REG0` a `%REG3`. Números inteiros (`5`, `-1`) são imediatos.
- O **último operando é o destino**.
- O Assembler escolhe a versão do comando pelo tipo dos operandos (registrador, imediato ou variável).

| Comando | Efeito |
|---|---|
| `add %rA %rB` / `add var %rB` / `add %rA var` / `add imm %rB` | `rB ← rA + rB`, `rB ← var + rB`, `var ← rA + var`, `rB ← imm + rB` |
| `sub %rA %rB` / `sub var %rB` | `rB ← rB − rA`, `rB ← var − rB` |
| `move var %rB` / `move %rA var` / `move %rA %rB` / `move imm %rB` | cópia (destino é o último operando) |
| `imul %rA %rB` / `imul var %rB` / `imul %rA var` / `imul imm %rB` | `rB ← rA * rB`, `rB ← var * rB`, `var ← rA * var`, `rB ← imm * rB` |
| `inc %r` | `r ← r + 1` |
| `jmp rotulo` | desvio incondicional |
| `jnn rotulo` | desvia se o resultado anterior **não** foi negativo |
| `jz rotulo` | desvia se o resultado anterior foi zero |
| `jeq %rA %rB rotulo` | desvia se `rA == rB` |
| `jlw %rA %rB rotulo` | desvia se `rA < rB` |
| `call rotulo` | empilha o endereço de retorno e desvia |
| `ret` | desempilha o endereço de retorno |

Exemplo (`fatorial.dsf`):

```
resultado
move 1 %REG0
move 6 %REG1
laco:
imul %REG1 %REG0
add -1 %REG1
jz fim
jmp laco
fim:
move %REG0 resultado
```

## Como a arquitetura funciona

### Barramentos e registradores

- `extbus1`: memória, IR, PC, REG0..REG3.
- `intbus1`: REG0..REG3 ↔ ULA.
- `intbus2`: PC, StkTOP, StkBOT, Flags ↔ ULA.
- `Flags`: bit 0 = Zero, bit 1 = Negativo.
- A ULA faz `Reg1 ← Reg0 + Reg1`, `Reg1 ← Reg0 − Reg1` e `Reg1++`. O resultado fica sempre em `Reg1`.

### Ciclo de execução

1. **Busca**: `IR ← mem[PC]`.
2. **Decodificação**: o opcode do IR escolhe o microprograma (`switch` em `decodeExecute`).
3. **Execução**: o microprograma lê os parâmetros avançando o PC, e termina com o PC na próxima instrução.
4. O opcode `-1` (final do `.dxf`) encerra o programa.

Os microprogramas seguem as regras do curso: sem `if`/`while`/`for`, sem funções e sem
parâmetros dentro dos comandos. Os desvios condicionais usam uma memória de status de
2 posições (`statusMemory`), em que o bit do flag escolhe entre "destino" e "próxima instrução".

### Opcodes

| Código | Comando | Código | Comando |
|---|---|---|---|
| 0 | addRegReg | 10 | inc |
| 1 | addMemReg | 11 | jmp |
| 2 | addRegMem | 12 | jnn |
| 3 | addImmReg | 13 | jz |
| 4 | subRegReg | 14 | jeq |
| 5 | subMemReg | 15 | jlw |
| 6 | moveMemReg | 16 | call |
| 7 | moveRegMem | 17 | ret |
| 8 | moveRegReg | 18–21 | imulRegReg, imulMemReg, imulRegMem, imulImmReg |
| 9 | moveImmReg | 22–23 | internos (fim do imul) |

### Pilha

A pilha é decrescente e fica logo abaixo das variáveis.

- `StkBOT` é o fundo (posição anterior à última variável) e `StkTOP` é a próxima posição livre. Os dois começam iguais; `StkTOP == StkBOT` significa pilha vazia.
- `call`: `mem[StkTOP] ← endereço de retorno; StkTOP--`. `ret`: `StkTOP++; PC ← mem[StkTOP]`.
- `StkTOP` e `StkBOT` só estão ligados à `intbus2`, então o acesso à memória passa pelo PC.
- Ao carregar o `.dxf`, o `readExec` percorre o programa, acha o menor endereço de variável usado e coloca a pilha logo abaixo dele (se não há variáveis, começa em 127).

### Multiplicação (`imul`)

A ULA não multiplica. A arquitetura reserva 96 posições de memória logo depois da memória do programa (endereços 128 a 223), usadas só pelo `imul`:

| Endereço | Conteúdo |
|---|---|
| 128..131 | cópia de REG0..REG3 (salvos antes do imul e restaurados depois) |
| 132 / 133 | multiplicando / multiplicador |
| 134 | resultado |
| 135 | destino (id do registrador ou endereço) |
| 136 | endereço de retorno |
| 138..210 | microprograma do laço de multiplicação |

Fluxo: o `imul` grava os operandos e o endereço de retorno nessa área e desvia o PC para
o laço. O laço salva REG0..REG3, soma o multiplicando tantas vezes quanto o multiplicador
(trocando o sinal dos dois se o multiplicador for negativo), restaura REG0..REG3 e termina
num opcode interno (22 ou 23) que grava o resultado no destino, atualiza os flags e volta
para a instrução seguinte.

## Formato do `.dxf`

Um número por linha: opcodes, parâmetros e endereços já resolvidos, terminando em `-1`.
Exemplo (`fibonacci.dxf`):

```
9 0 0 9 1 1 9 10 2 8 0 3 0 1 3 8 1 0 8 3 1 3 -1 2 13 28 11 9 7 0 127 -1
```
(um número por linha no arquivo)

## Problemas comuns

| Sintoma | Causa e solução |
|---|---|
| `FileNotFoundException: x.dsf` | O `.dsf` não está na pasta atual. Confira com `dir *.dsf` e passe o nome sem extensão. |
| `package components does not exist` | Compile a partir de `src`, incluindo a pasta `components`. |
| `package org.junit does not exist` | Coloque os jars em `lib/` e use `-cp "..\lib\*"`. |
| `FATAL ERROR! Invalid command or parameters` | Há uma linha inválida no `.dsf` (comentário, comando inexistente, forma que não existe, como `imul 4 x`). |
| `.class` antigos | Apague o conteúdo de `bin/` e compile de novo. |
| PowerShell e `*.java` | O PowerShell não expande curingas para o `javac`; use o `Get-ChildItem` do comando de compilação. |
