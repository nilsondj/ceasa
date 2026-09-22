# Fase 2 — Regras de Negócio: Módulo Vendas, PDV e Comissões

> Quinto e último módulo do conjunto original de Fase 2, cobrindo o domínio já mapeado em dados na
> Fase 1 ([data-model/09-vendas-comissoes-metas-pdv-tef.md](../data-model/09-vendas-comissoes-metas-pdv-tef.md)):
> PDV/caixa/TEF, comissão de vendedor e régua de parâmetros, base analítica de vendas e metas, e
> agendamento de serviço/entrega com integrações externas (M1, VTEX, billing). O maior módulo
> documentado até agora — 78 arquivos candidatos, ~3.400 linhas de documentação.

## Documentos

| Sub-tema | Arquivo |
|---|---|
| PDV, Caixa Financeiro e TEF | [05a-pdv-caixa-tef.md](05a-pdv-caixa-tef.md) |
| Comissão de Vendedor, Régua de Parâmetros e Extrato | [05b-comissao-regua-extrato.md](05b-comissao-regua-extrato.md) |
| Base de Vendas (VMBASE/VMOBJ), Cupom Fiscal e Metas | [05c-base-vendas-cupom-metas.md](05c-base-vendas-cupom-metas.md) |
| Agendamento de Serviço/Entrega e Integrações E-commerce | [05d-agendamento-integracoes-ecommerce.md](05d-agendamento-integracoes-ecommerce.md) |

## Nota sobre o processo de apuração deste módulo

Diferente dos quatro módulos anteriores, a rodada de agentes deste módulo teve problemas reais de
execução que vale registrar para quem for repetir o processo em módulos futuros:
- Todos os 4 agentes de primeiro nível falharam de uma vez por limite de uso da conta e precisaram
  ser relançados do zero.
- Na segunda tentativa, o agente responsável por PDV/Caixa/TEF (`05a`) — o sub-tema com mais
  arquivos grandes (`caixa.prg`, `caixa_lib.prg`) — abriu 9 sub-agentes próprios em vez de ler o
  código diretamente, e por várias rodadas encerrou seu turno apenas dizendo "vou aguardar" sem
  consolidar nada, mesmo depois de instruções explícitas para escrever o arquivo imediatamente.
  O arquivo final só foi fechado depois de múltiplas intervenções diretas; mesmo assim, ele fechou
  a primeira versão do documento citando 11 lacunas quando na verdade grande parte do conteúdo já
  tinha sido produzido por seus próprios sub-agentes e só não havia sido incorporado. Essa lacuna
  (funções `Lanca*` de formas de pagamento e o fluxo `FatAntec`/Venda Futura) foi fechada
  manualmente nesta sessão a partir do conteúdo que os sub-agentes já haviam entregue.
- Os outros 3 agentes (`05b`, `05c`, `05d`) processaram tudo diretamente, sem sub-agentes, e
  fecharam corretamente na primeira ou segunda tentativa.
- **Lição para próximos módulos**: quando um arquivo é grande demais para um único agente (ex.
  `caixa_lib.prg`, `trocas.prg`), a estratégia que funcionou bem no restante da Fase 2 é orientar o
  próprio agente a usar grep para localizar e ler funções específicas sequencialmente — pedir a ele
  para abrir vários sub-agentes próprios tende a gerar mais coordenação do que resultado.

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Inconsistência Oracle vs. legado em `LancaFinanceira` (possível bug de migração)
Para um grupo específico de planos de financiamento, o caminho Oracle **bloqueia** exatamente a
mesma condição que o caminho DBF legado **libera** (`caixa.prg:11849` vs. `11858`) — lógica
efetivamente invertida entre os dois. Precisa validação com o time antes de decidir qual
comportamento é o correto para a reescrita — não presumir que "o caminho Oracle está certo" só
por ser o mais recente. Ver [05a §4.3](05a-pdv-caixa-tef.md).

### 🔴 Mensagem de erro crítica desativada silenciosamente em `ConfRecCX`
A validação de Troco em Lista de Casamento continua **bloqueando** o fechamento de caixa quando
os pedidos não pertencem à mesma lista, mas a mensagem que explicaria o motivo ao operador está
comentada em ambos os caminhos de código — o usuário só vê a rejeição, sem entender por quê. Ver
[05a §4.7](05a-pdv-caixa-tef.md).

### 🟡 Correção de nomenclatura: FMP/FMPBEM e "assinatura digital" não são o que o nome sugere
`FMP`/`FMPBEM` não são financiamento/parcelamento — são campanha de pontos e cadastro fiscal "MP
do Bem". `api-fastsignature.prg` não é assinatura digital de documento — é uma segunda linha de
assinatura recorrente paga, estruturalmente idêntica ao Fast Prime. Mais dois casos que se somam
à lista já longa de nomenclatura enganosa encontrada desde a Fase 1. Ver
[05d](05d-agendamento-integracoes-ecommerce.md).

### 🟡 "Cupom de desconto" não existe neste domínio
`CUPON`/`CUPON_CP` são o cupom fiscal ECF (documento impresso), não um mecanismo de desconto
promocional — não há entidade de "cupom de desconto" no sistema legado dentro do escopo
investigado. Ver [05c](05c-base-vendas-cupom-metas.md).

### 🟡 Dois motores de agendamento de instalação coexistindo
Confirma o mesmo padrão já visto no módulo Trocas (migração incompleta de FAGINST/FAGLOG para
microsserviço externo): agendamento tem um motor legado e um motor novo via API cujo código real
está fora do escopo lido nesta rodada — sinalizado como ponto crítico para uma investigação
futura dedicada. Ver [05d](05d-agendamento-integracoes-ecommerce.md).

### 🟡 Máquina de estados de Venda Futura/Remessa não documentada anteriormente
`TLOJFAT.fflag`/`TLOJVF.vflag` controlam um ciclo de vida completo (pendente → parcial → atendida,
mais um estado de "emissão interrompida" que exige inutilização manual pela TI, sem caminho de
recuperação automático) que não havia sido capturado na Fase 1. Recomenda-se modelar como enum
explícito na reescrita. Ver [05a §5.1](05a-pdv-caixa-tef.md).

### 🟢 Confirmações úteis
- `limite_pedido.prg` é controle logístico de peso/volume do CD, não limite de venda por
  vendedor — mais uma correção de nomenclatura resolvida antes de virar código errado.
- O mecanismo `Regua()`/`GANREGUA` (parâmetros configuráveis usado em todo o GAN, citado em
  praticamente todos os módulos já documentados) teve seu funcionamento interno mapeado pela
  primeira vez: armazenamento Oracle com fallback DBF, cache em memória por processo sem
  invalidação entre processos. Isso é referência importante para qualquer outro módulo que use
  `Regua()` — inclusive os já documentados. Ver [05b](05b-comissao-regua-extrato.md).

## O que isso significa para uma reescrita em Java

1. Validar com o time de negócio qual dos dois caminhos (Oracle/legado) de `LancaFinanceira` é o
   comportamento correto antes de portar a regra de elegibilidade de plano.
2. Decidir conscientemente se a mensagem de erro do Troco de Lista de Casamento em `ConfRecCX`
   deve ser reativada na reescrita — hoje o comportamento é "bloqueia sem explicar".
3. Modelar o mecanismo de parâmetros configuráveis (`Regua`) como um serviço de configuração
   centralizado com cache explícito e invalidação — não um acesso direto a tabela espalhado pelo
   código, como hoje.
4. Modelar o ciclo de vida de Venda Futura/Remessa como máquina de estados explícita.
5. Antes de portar agendamento de serviço, confirmar qual dos dois motores (legado vs.
   microsserviço) é o alvo real — o mesmo cuidado já recomendado para Garantia de Instalação no
   módulo Trocas.

## Metodologia (igual à dos módulos anteriores, com a ressalva do processo descrita acima)
Leitura integral dos arquivos pequenos/médios; para os arquivos muito grandes (`caixa.prg`,
`caixa_lib.prg`, `loja.prg`, `internet.prg`, `gerencial.prg`, `ger_extrvend.prg`) e as bibliotecas
compartilhadas `ganlib1-6.prg`/`lib_bi.prg`, grep de declarações de função por palavras-chave do
sub-tema seguido de leitura apenas do corpo das funções candidatas. Toda regra cita a fonte; toda
dedução sem confirmação explícita está marcada **[INFERÊNCIA]**. Cada documento termina com uma
lista de pontos que precisam de validação humana antes de qualquer reescrita.
