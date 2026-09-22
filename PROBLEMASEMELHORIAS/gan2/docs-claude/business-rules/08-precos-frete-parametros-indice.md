# Fase 2 — Regras de Negócio: Módulo Preços, Frete e Parâmetros

> Oitavo módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/10-precos-frete-parametros.md](../data-model/10-precos-frete-parametros.md)):
> parâmetros centrais do sistema (`SPARAMTO`), tabela de preço/celular (`FTABPR`/`FTABCEL`),
> cálculo de frete e agendamento de entrega (`ETABFRETE`/`FRETES`), e natureza de operação/
> calendário/dias de prazo (`SNOP`/`CALENDARIO`/`DIASIMPRM`).

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Parâmetros Centrais do Sistema (SPARAMTO) | [08a-parametros-sparamto.md](08a-parametros-sparamto.md) |
| Tabela de Preço e Tabela de Celular | [08b-tabela-preco-celular.md](08b-tabela-preco-celular.md) |
| Cálculo de Frete e Agendamento de Entrega | [08c-frete-agendamento-entrega.md](08c-frete-agendamento-entrega.md) |
| Natureza de Operação, Calendário e Dias de Prazo | [08d-natureza-operacao-calendario.md](08d-natureza-operacao-calendario.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Rotina de travamento de emissão de notas está totalmente morta, com campo órfão em produção
`congela.prg` — cuja tela permitiria travar/destravar o spool de impressão de NF — executa
`Myalert("Rotina Desativada"); break` na segunda linha executável, tornando código morto toda a
lógica abaixo (inclusive `imprnfprt2()`, chamada só por ela). `reimp_nf.prg`, outro ponto que
gravava o mesmo campo (`SPARAMTO->PCONG`), também está desativado (`quit` logo após abrir). Se
alguma filial tiver hoje `PCONG > 0` (travada), **não há nenhuma rotina ativa no sistema capaz de
destravá-la pela interface** — só edição direta no Oracle. Ver [08a](08a-parametros-sparamto.md).

### 🔴 Feature-flag de runtime decide, por tipo de documento, entre sequence Oracle e contador legado com lock manual
`regua("_SEQUENCES_INATIVAS")` é consultada por `PegaId()`/`ConsultaId()` a cada emissão de
documento: se o tipo **não** está nessa lista, usa sequence Oracle (`NEXTVAL`, atômico); se
**está**, volta ao mecanismo antigo — campo numérico do registro `SPARAMTO` da filial, com
`RLock()` em loop de espera indefinida (sem timeout) como serialização pessimista. Não há garantia
estática de que um tipo de documento sempre usa sequence — um operador pode, sem deploy, forçar
qualquer tipo de volta ao caminho legado incluindo-o na lista. Ver [08a](08a-parametros-sparamto.md).

### 🔴 Função de preço/venda aprova automaticamente sem alçada humana localizada (mesmo padrão já visto em Catálogo e Financeiro)
`rtabelaE` (`ganlib6.prg`, motor central de recálculo de `FTABPR`) tem lógica de aprovação
automática (`BAPROV`) que inclui uma **lista hardcoded de nomes de ex-funcionários**. Este é o
terceiro caso confirmado nesta Fase 2 de aprovação sem gate humano explícito (os outros dois:
preço em `revetb.prg` no módulo Catálogo, pedido de compra em `edifat.prg` no módulo Financeiro) —
reforça a recomendação já registrada de uma varredura dedicada por todos os pontos de "aprovação
automática" do sistema antes de definir o modelo de governança da reescrita. Ver
[08b](08b-tabela-preco-celular.md).

### 🔴 Função corrigida de CFOP existe no código-fonte mas nunca é chamada — bug conhecido continua em produção
`Retorna_CfOP_New()` (`ganlib4.prg:38493`) é uma versão corrigida de `Retorna_CfOP()`, com um
comentário do próprio autor documentando 5 problemas corrigidos (`[C1]`–`[C5]`) — incluindo um bug
funcional real (`[C3]`): o tipo de movimento `"R2"` (devolução de venda) cai no primeiro `case` que
bate no `do case`, que **não considera substituição tributária**, quando deveria cair no bloco que
considera. Busca por `Retorna_CfOP_New(` no repositório inteiro retorna **zero chamadas** — todos
os ~154 pontos de chamada de `Retorna_CfOP(` continuam usando a versão com o bug conhecido. Ver
[08d](08d-natureza-operacao-calendario.md).

### 🟡 Campo de configuração nunca funcional, mas ainda consumido em cálculo de prazo
`DIASIMPRM.DIASIMPRM` (prazo geral de antecedência) nunca é gravado com valor diferente de zero em
nenhuma versão histórica do arquivo — o campo de entrada correspondente está comentado na tela de
cadastro há várias revisões. Mesmo assim, o valor é lido e usado em `lib_m1.prg:8712-8716` para
calcular prazo de remessa, tornando essa comparação sempre equivalente a comparar contra a data de
hoje. A regra realmente funcional (prazo por dia da semana, `busca_prazo_remessa()`) está nos 7
campos por dia da semana da mesma tabela, que funcionam normalmente. Ver
[08d](08d-natureza-operacao-calendario.md).

### 🟡 Cadastro de Natureza de Operação (SNOP) não tem nenhuma tela de manutenção localizada
Todo uso de `SNOP` no código pesquisado é leitura (`DbSeek`) — nenhum ponto de gravação foi
encontrado. Presume-se povoamento direto via SQL/DBA ou rotina fora do escopo varrido; precisa
confirmação antes de assumir que a reescrita não precisa de tela de cadastro. Mesmo padrão de
"tabela sem tela encontrada" já registrado para `CALENDARIO` (calendário de coleta/entrega): CRUD
completo existe, mas nenhum consumidor de regra de negócio foi localizado fora da própria tela —
pode ser consumida por sistema externo (TMS) ou ser funcionalidade morta. Ver
[08d](08d-natureza-operacao-calendario.md).

### 🟡 Dois critérios divergentes de "existe tabela de frete aplicável" coexistem
`ExisteTabelaFrete()` (fluxo legado) aceita o primeiro match da cascata de 4 níveis mesmo com todos
os valores zerados, delegando a decisão de "cobra ou não" para uma função separada
(`VaiCobrarFrete()`); `ProcuraTabelaFrete()` (fluxo IFRS15) já embute esse critério dentro da
própria cascata, tratando um registro zerado como "não configurado" e continuando a busca. As duas
funções convivem no código atual sobre a mesma tabela `ETABFRETE`. Ver
[08c](08c-frete-agendamento-entrega.md).

### 🟡 Classificação de tipo de transporte usa critério assimétrico entre dois ramos do código
`FindTipTransp()` decide entre transportadora "courier/capital" (FTC) e "território" (FTT) checando
a existência do código da transportadora em `ECIDENTCEP` — mas a lógica está invertida conforme o
campo `DTRANSP` do item do carrinho esteja preenchido ou vazio (achar em `ECIDENTCEP` → FTC num
ramo, achar em `SCADGER` → FTT no outro). Vale confirmar se é intencional ou bug de manutenção
histórica. Ver [08c](08c-frete-agendamento-entrega.md).

### 🟡 Estado de uma fatura de frete a pagar é uma combinação de 4 booleanos, não uma máquina de estados explícita
Se uma fatura de frete permite edição, consulta apenas, ou reabertura pontual depende da combinação
de `FRETES->TFTCTP`, `TFFLAGCTB`, `TCTP->TPBAIX` e `lBloqueioLanctoFrete` — nenhum campo único
centraliza o estado. Candidato natural a enum/máquina de estados explícita
(`ABERTA`/`EFETIVADA`/...) na reescrita. Ver [08c](08c-frete-agendamento-entrega.md).

### 🟢 Confirmações úteis
- **`ConsultaId()` é estritamente somente-leitura** e nunca deve ser usada para gerar um número
  novo — só `PegaId()` reserva/incrementa. Confusão entre as duas é o risco de reimplementação mais
  citado em [08a](08a-parametros-sparamto.md).
- **`FTABCEL->CCODPLA` não é o código de plano comercial** (contradiz hipótese do modelo de dados
  da Fase 1) — é um ID sequencial interno gerado por `pegaid()`. Ver
  [08b](08b-tabela-preco-celular.md).
- **`MRPSNOP` (log de importação de transferência do Supply/MRP) não tem nenhuma relação com `SNOP`**
  (Natureza de Operação fiscal) — apenas compartilha o prefixo do nome, mesma armadilha de nomenclatura
  já vista em outros módulos (ex.: `TLOJMOV`, `JCOMP`/`JCADOC`). Ver
  [08d](08d-natureza-operacao-calendario.md).
- **Três conceitos de "calendário" sem relação entre si**: `CALENDARIO` (coleta/entrega, sem
  consumidor localizado), `ECALEND` (feriados nacional/estadual/municipal, efetivamente usado por
  `eh_feriado()`/`retorna_dia_util()`) e `CALEND_SEMANAL` (coluna de `CADAGENDA`, roteirização de
  veículo). A checagem de feriado mais usada no sistema (`feriado()`) não usa nenhuma das três —
  lê `TFERIADO` mais uma lista fixa hardcoded de 8 feriados nacionais, sem cobrir feriados móveis.
  Ver [08d](08d-natureza-operacao-calendario.md).
- **Rateio de frete a pagar entre notas fiscais (`frateioFrete`) é proporcional à cubagem**, com a
  última nota processada absorvendo o resíduo de arredondamento — evita perda de centavos no
  fechamento da fatura. Ver [08c](08c-frete-agendamento-entrega.md).
- **`gi_rel_os.prg` não é sobre frete** — é extração de relatório de agendamento de instalação de
  serviço (GI/Garantia Integral), com dois modos de carga coexistindo (SQL legado `GI_AGENDA`/`GI_OS`
  vs. API externa "SI", mesmo padrão de migração incompleta já visto em outras áreas do sistema). Ver
  [08c](08c-frete-agendamento-entrega.md).
- **`lib_supply.prg` confirmado sem nenhuma relação com frete** — grep por `etabfrete->`/`fretes->`
  não retornou ocorrências nas 642 linhas do arquivo. Ver [08c](08c-frete-agendamento-entrega.md).

## O que isso significa para uma reescrita em Java

1. Confirmar em produção o valor atual de `regua("_SEQUENCES_INATIVAS")` antes de decidir se o
   gerador de identificadores em Java precisa suportar um caminho legado equivalente ao de
   `SPARAMTO`, ou se pode assumir sequence/gerador centralizado puro.
2. Decidir se a funcionalidade de "congelamento de spool de impressão de NF" (`congela.prg`) deve
   ser recriada no sistema novo ou formalmente descontinuada — e levantar se alguma filial está
   hoje com `PCONG > 0` sem forma de destravar.
3. Fazer a varredura dedicada, já recomendada nos módulos Catálogo e Financeiro, por todos os
   pontos de aprovação automática sem gate humano — agora com um terceiro caso confirmado
   (`rtabelaE`/preço de venda).
4. Levar ao time fiscal o bug `[C3]` de `Retorna_CfOP()` (substituição tributária não considerada
   para devolução tipo `"R2"`) e decidir se a reescrita deve seguir a lógica documentada como
   correta em `Retorna_CfOP_New` ou replicar o comportamento atual por compatibilidade histórica de
   CFOPs já emitidos.
5. Modelar o estado de uma fatura de frete a pagar como máquina de estados explícita, não como
   combinação de 4 flags booleanas independentes.
6. Unificar os dois critérios divergentes de "existe tabela de frete aplicável"
   (`ExisteTabelaFrete` vs. `ProcuraTabelaFrete`) em uma única regra na reescrita.
7. Confirmar com o time de logística se `CALENDARIO` (coleta/entrega) e `SNOP` são efetivamente
   consumidos por algum processo externo antes de decidir se a reescrita precisa de telas de
   manutenção equivalentes.

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg`, grep
de declarações de função/pontos de escrita (`:=`, `replace`, `add_rec`, `rec_lock`) por
palavras-chave do sub-tema seguido de leitura apenas do corpo das funções candidatas. Toda regra
cita a fonte; toda dedução sem confirmação explícita está marcada **[INFERÊNCIA]**. Cada documento
termina com uma lista de pontos que precisam de validação humana antes de qualquer reescrita.
