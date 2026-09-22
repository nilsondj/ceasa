# Fase 2 — Regras de Negócio: Módulo Fiscal Entrada e EDI de Compras

> Nono módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/02-fiscal-entrada-edi-compras.md](../data-model/02-fiscal-entrada-edi-compras.md)):
> notas fiscais de entrada (`ERENT`/`ERECOMP`/`EREMAT_CP`), custo de reposição e rebate de
> fornecedor (`EC_ERE`/`ECREPOS`/`ECREPOSUF`/`ECREBATE`/`ECREBPOS`), motor de EDI de reposição
> automática (`EDIEST`/`EDIDISP`/`EDIVEN`/`EDIGER`/`EDICPG`), agendamento de carga em doca
> (`CARGAENTCP`) e contabilização automática para SAP (`ECADMOVSAPI`/`FSAPCTB`).

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Notas Fiscais de Entrada (ERENT/ERECOMP/EREMAT_CP) | [09a-notas-fiscais-entrada.md](09a-notas-fiscais-entrada.md) |
| Custo de Reposição e Rebate de Fornecedor | [09b-custo-reposicao-rebate.md](09b-custo-reposicao-rebate.md) |
| EDI de Reposição Automática | [09c-edi-reposicao-automatica.md](09c-edi-reposicao-automatica.md) |
| Agendamento de Carga em Doca e Contabilização SAP | [09d-carga-doca-contabilizacao-sap.md](09d-carga-doca-contabilizacao-sap.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Motor de reposição automática gera e auto-aprova pedido de compra, sem gate humano
`edifat.prg` (fora do escopo formal da Fase 1, mas indispensável para entender o motor de EDI) é
quem efetivamente calcula a quantidade a repor e **gera o pedido de compra já como
`APROVADO_PARA_ENVIO_AO_FORNECEDOR`**, pulando o estado `PENDENTE_APROVACAO` que a própria máquina
de estados prevê. Este é o **quarto caso confirmado** nesta Fase 2 de aprovação automática sem
alçada humana (os outros três: preço em `revetb.prg`/Catálogo, pedido de compra em
`edifat.prg`/Financeiro — mesmo arquivo, achado relacionado —, preço de venda em
`rtabelaE`/Preços). Reforça ainda mais a necessidade de uma varredura dedicada por todos os pontos
de aprovação automática antes de decidir o modelo de governança da reescrita. Ver
[09c](09c-edi-reposicao-automatica.md).

### 🔴 Controle de limite de quantidade de rebate está efetivamente inerte
O campo `ECREBPOS.EQUANT_US` (quantidade já utilizada de uma posição de rebate) **nunca é
incrementado em nenhum ponto do código-fonte pesquisado** — confirmado por grep exaustivo — o que
torna o controle de limite (`EQUANT` vs. `EQUANT_US`) inoperante na prática, exceto para posições
retroativas que já nascem 100% utilizadas. Ver [09b](09b-custo-reposicao-rebate.md).

### 🔴 Rebate em tempo real na venda migrou para um schema paralelo não coberto pelas tabelas legadas
Desde 2021 ("Premium Seller", ticket PPM561), o rebate calculado em tempo real no momento da venda
(`valor_rebate()`/`gera_reb()`) passou a usar um schema inteiramente separado, `RB_FICHA_REBATE*`,
que **nunca lê nem grava** `ECREBATE`/`ECREBPOS`. As tabelas legadas documentadas na Fase 1 hoje
cobrem apenas o lado de compra (rebate negociado com fornecedor), não mais o lado de venda —
implicação direta para o escopo de uma reescrita em Java: replicar só `ECREBATE`/`ECREBPOS` deixaria
de fora todo o fluxo de rebate ativo hoje na venda. Ver [09b](09b-custo-reposicao-rebate.md).

### 🔴 Decisão de gravar em EREMAT_CP (só livro fiscal) vs. ERECOMP (movimenta estoque) é por rotina inteira, não por item
Ao contrário do que a redação da Fase 1 sugeria, a escolha entre as duas tabelas não é uma condição
avaliada item a item — é uma decisão de qual **função inteira** é chamada (`Reg_NF_Ent_LF` sempre
grava em `EREMAT_CP`; o resto do sistema sempre grava em `ERECOMP`). Uma rotina de emissão de nota
complementar de ICMS (`entrada_autom()`) chega a gravar um **item fictício** (código 40, quantidade
1, R$ 0,01) em `EREMAT_CP`, com um comentário do próprio autor (`// Confirmar`) indicando incerteza
sobre a própria correção do valor. Ver [09a](09a-notas-fiscais-entrada.md).

### 🔴 Extração fiscal (SPED) pode omitir silenciosamente documentos sem itens em nenhuma das duas tabelas
Se um documento de entrada não tiver itens gravados nem em `ERECOMP` nem em `EREMAT_CP` (por
qualquer falha no fluxo de gravação), a rotina de extração fiscal simplesmente **não o inclui** no
arquivo gerado, sem alerta — risco de nota "invisível" para o SPED/EFD. Ver
[09a](09a-notas-fiscais-entrada.md).

### 🔴 `sap_cont_auto.prg` não é motor automático — é tela de reconciliação manual; `FSAPCTB` só é alimentada por arquivo externo
Contrário à leitura inicial da Fase 1 (que descrevia `sap_cont_auto.prg` como "motor de
contabilização automática"), o arquivo é na verdade uma **tela de reconciliação manual de arquivos
CSV (CAT42/BITSYS)**, operada por clique do usuário. Busca exaustiva por `DbAppend`/`INSERT INTO`
em todo o repositório não encontrou nenhuma rotina que grave diretamente em `FSAPCTB` — a tabela é
alimentada **exclusivamente por importação de arquivo texto externo** (`sap*.txt`, formato SDF),
cuja origem está fora do código-fonte GAN disponível. Isso muda significativamente o que uma
reescrita em Java precisa replicar: não um motor de geração de lançamentos, mas um importador de
arquivo com um parser de layout de posição fixa. Ver [09d](09d-carga-doca-contabilizacao-sap.md).

### 🟡 Corretor de NFe corrige rejeições da SEFAZ por casamento de texto literal da mensagem de erro
`corretor_nfe.prg` decide qual correção aplicar comparando o texto (inclusive variações para
encoding corrompido) da mensagem de rejeição devolvida pela SEFAZ — frágil a qualquer mudança de
redação da mensagem oficial. Pelo menos duas dessas correções alteram **cadastro de terceiro**
(`SCADGER->RINSC`/`RME`) como efeito colateral permanente de uma única nota rejeitada, não apenas o
documento fiscal em si. Ver [09a](09a-notas-fiscais-entrada.md).

### 🟡 Restrições hardcoded por nome de usuário e por marca de produto descontinuada no fluxo de devolução
O fluxo de devolução de venda (`TTIPDOC="DV"`) tem checagens de prazo (45 dias, "art. 452") e
bloqueios adicionais hardcoded por nomes de usuários específicos e por marcas de produto já
descontinuadas (Compaq, Telesp, 3COM, IBM) — mesmo antipadrão de hardcoding de identidade já
documentado em outros módulos desta Fase 2. Ver [09a](09a-notas-fiscais-entrada.md).

### 🟡 "Custo por Filial" (RFS37004) é decidido registro a registro, não por um toggle global
Diferente do que uma leitura superficial sugeriria, a granularidade da chave de `ECREPOSUF`
(`RUFIL` preenchido ou vazio) é decidida **por registro individual**, via
`ecreposuf->RUFIL $ Regua("_FILCUSTOREP_EXC")` — não por um parâmetro de sistema único e global.
Uma tabela com chave de granularidade mista (produto+UF puro e produto+UF+filial coexistindo)
precisa ser tratada com cuidado ao desenhar a chave primária equivalente em Java. Ver
[09b](09b-custo-reposicao-rebate.md).

### 🟢 Confirmações e correções úteis
- **Dois motores de EDI distintos, não um só**: `edi.prg` apenas consolida estoque/vendas e exporta
  arquivos para o fornecedor decidir (estilo VMI); é `edifat.prg` quem calcula e gera o pedido de
  compra. A Fase 1 tratava os dois como um único domínio. Ver [09c](09c-edi-reposicao-automatica.md).
- **`EDIDISP` não é uma "lista de produtos participantes"** como a Fase 1 supunha — é um
  livro-razão de saldo negociado com o fornecedor, usado para bloquear vendas no PDV/pré-venda
  quando o saldo se esgota. Ver [09c](09c-edi-reposicao-automatica.md).
- **Layout exato do campo `REFERENCIA` de `FSAPCTB`** confirmado via leitura das posições `SubStr`
  em `atualizabasectb.prg` — e identificada uma tabela adicional não documentada na Fase 1,
  `ECADMOVSAPC`, que intermedeia parâmetros de sistema e a chave de regra de `ECADMOVSAPI`. Ver
  [09d](09d-carga-doca-contabilizacao-sap.md).
- **Existe uma tabela-cabeçalho irmã de `CARGAENTCP` não documentada na Fase 1**: `CARGAENT`
  (relação 1:N). O número da carga só é válido/localizável no dia corrente — numerador zerado
  diariamente por filial. Ver [09d](09d-carga-doca-contabilizacao-sap.md).
- **Não há tolerância percentual na conferência de carga**: quantidade recebida nunca pode exceder
  a faturada; falta vira devolução (`FDEVFOR`); recusa total da nota não gera remito algum. Ver
  [09d](09d-carga-doca-contabilizacao-sap.md).
- **`rot_medmovel.prg` não pertence a este domínio** — apesar do nome sugerir custo médio de
  entrada, ele ajusta o custo médio móvel de `ESTOQ` (módulo Estoque), não `EC_ERE`/`ECREPOS`. Ver
  [09b](09b-custo-reposicao-rebate.md).

## O que isso significa para uma reescrita em Java

1. Fazer, com prioridade alta, a varredura dedicada (já recomendada em 3 módulos anteriores) por
   todos os pontos de aprovação automática sem gate humano — agora com um quarto caso confirmado
   (`edifat.prg`/pedido de reposição automática).
2. Decidir se a reescrita replica um "controle de limite de rebate" funcional (`EQUANT`/
   `EQUANT_US`), já que o legado nunca o operacionalizou de fato — implementar do zero, não portar
   o comportamento atual.
3. Levantar com o time de negócio o schema `RB_FICHA_REBATE*` (fora do código-fonte GAN
   pesquisado) antes de decidir o escopo real de rebate a replicar — o legado documentado aqui
   cobre só compra, não venda.
4. Modelar explicitamente a regra "rotina inteira decide ERECOMP vs. EREMAT_CP" como uma escolha de
   caminho de processamento na entrada do fluxo, não como uma condição por item.
5. Investigar se a omissão silenciosa de documentos sem itens na extração fiscal já causou lacunas
   reais no SPED antes de decidir se a reescrita deve apenas alertar ou bloquear ativamente esse
   caso.
6. Tratar `FSAPCTB` como um importador de arquivo externo de layout fixo (não um motor de geração
   de lançamentos) — o parser de posição fixa do campo `REFERENCIA` precisa ser replicado com
   exatidão, incluindo a tabela `ECADMOVSAPC` recém-identificada.
7. Substituir o casamento de texto literal de `corretor_nfe.prg` por um código de erro estruturado
   da SEFAZ, e isolar qualquer alteração de cadastro de terceiro do simples processamento de uma
   rejeição de nota.

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg`,
`caixa_lib.prg`, `gan_1.prg`/`gan_2.prg` e `edi.prg`, grep de declarações de função e pontos de
escrita (`:=`, `replace`, `add_rec`, `rec_lock`, `DbAppend`) por palavras-chave do sub-tema, seguido
de leitura apenas do corpo das funções candidatas. Toda regra cita a fonte; toda dedução sem
confirmação explícita está marcada **[INFERÊNCIA]**. Cada documento termina com uma lista de pontos
que precisam de validação humana antes de qualquer reescrita.
