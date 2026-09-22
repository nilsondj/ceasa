# Fase 2 — Regras de Negócio: Módulo Integrações Externas, RH e Diversos

> Décimo módulo da Fase 2, cobrindo o domínio já mapeado em dados na Fase 1
> ([data-model/11-integracoes-externas-rh-diversos.md](../data-model/11-integracoes-externas-rh-diversos.md)):
> assistência técnica/RMA (`EATEC`/`EATEC_LOG`/`EATEC_R`/`EFICHATR`) e devolução ao fornecedor
> (`PDEVCOMP`/`PDEVCOMPITENS`), controle de ICMS-ST/importação de NFS-e/PIS-COFINS de entrada/
> consignação de terceiros (`STCONTROLE`/`NFEIMPORTA`/`PISCOENT`/`ETERCMOV`), CRM/marketing/
> Correios/normativos internos (`EXTPESQ`/`FCORREIO`/`LOG_CLI`/`EDADOSINP`/`EFABRIC`/`FOPECEL`/
> `CTRLARQM`/`CARQNORMA`), e RH — ponto eletrônico e pontos de vendedor (`RHPONTO`/`RHLIBTAC`/
> `RHVEND`/`RHVENDED`). É o domínio mais heterogêneo da Fase 2: um agrupamento de sub-temas
> menores e relativamente independentes, não um único fluxo de negócio coeso.

## Documentos

| Sub-tema | Arquivo |
|---|---|
| Assistência Técnica (RMA) e Devolução ao Fornecedor | [10a-assistencia-tecnica-devolucao-fornecedor.md](10a-assistencia-tecnica-devolucao-fornecedor.md) |
| Controle de ICMS-ST, Importação de NFS-e, PIS/COFINS de Entrada e Consignação | [10b-controle-st-nfse-piscofins-consignacao.md](10b-controle-st-nfse-piscofins-consignacao.md) |
| CRM/Marketing, Correios, Normativos Internos e Diversos | [10c-crm-correios-normativos-diversos.md](10c-crm-correios-normativos-diversos.md) |
| RH — Ponto Eletrônico e Pontos/Bônus de Vendedor | [10d-rh-ponto-eletronico-pontos-vendedor.md](10d-rh-ponto-eletronico-pontos-vendedor.md) |

## Achados que exigem atenção antes de qualquer reimplementação

### 🔴 Motor de apuração de pontos de campanha está morto desde 2007; sucessor grava sem trilha de auditoria
`mpoint.prg` — que implementaria toda a lógica de apuração de pontos de vendedor por campanha —
executa `GravaJob("mpoint"); close all; quit` logo no início de `main()`, tornando 96% do arquivo
(quase 1.000 linhas) código morto desde um comentário datado de 2007. O sucessor ativo,
`gan_abce.prg` (fora do escopo original da Fase 1, descoberto durante este levantamento), é uma
tela de digitação manual de pontos sem nenhuma validação contra vendas reais e sem trilha de
auditoria — apenas uma confirmação S/N. `RHVEND->HPGANHO` não tem nenhum ponto de escrita ativo em
todo o código-fonte pesquisado. Ver [10d](10d-rh-ponto-eletronico-pontos-vendedor.md).

### 🔴 Dois caminhos de débito de pontos no PDV, um sem nenhuma checagem de saldo
Existem dois caminhos de código desconectados para debitar `RHVEND->HPUSADO` no fechamento de
venda: um com checagem de saldo disponível, outro (`AtuMatchPoint`, condição "MP") sem checagem
alguma — pode levar o saldo de pontos do vendedor a negativo silenciosamente. Ver
[10d](10d-rh-ponto-eletronico-pontos-vendedor.md).

### 🔴 Campo de vínculo documentado na Fase 1 está morto há mais de 14 anos; vínculo real nunca documentado
`PDEVCOMP->SFICHATEC` (vínculo entre devolução ao fornecedor e ficha de assistência técnica) nunca
é gravado em nenhum ponto do código-fonte — confirmado por grep exaustivo — e está guardado por um
comentário no código dizendo "remover este bloco após 01/04/2012", ainda presente 14+ anos depois.
O vínculo real entre ficha técnica e pedido de devolução de compra é feito por uma tabela de junção
não documentada na Fase 1, `PDEVFICHAT`. Ver
[10a](10a-assistencia-tecnica-devolucao-fornecedor.md).

### 🔴 Controle de ICMS-ST nunca é criado automaticamente — só existe para o que já foi confirmado como pago
`STCONTROLE` não é populado ao gravar uma nota de entrada (`ERENT`); só é criado manualmente pela
tela de confirmação de pagamento de `relst.prg`, e só quando o item é marcado como pago. Isso
significa que **pendências de recolhimento de ST não deixam nenhum registro rastreável** — o
oposto do propósito de controle da tabela. Um relatório de "ST não pagos" em `relsupplyst.prg`
parece sempre retornar zero linhas por um problema estrutural na ordenação do índice de busca por
data. Ver [10b](10b-controle-st-nfse-piscofins-consignacao.md).

### 🔴 Endpoints principais da API de alteração de cliente não gravam nenhum log de auditoria
`LOG_CLI` (log de auditoria de cliente) cobre apenas bloqueio/desbloqueio, mudança de status PJ, e
sincronização de Lista de Casamento — os endpoints principais da API de mutação de cliente
(`postCustomer`, `postCustomerAddress`, `postContacts`) **não gravam log algum**. Há também um bug
onde o log é commitado antes da mutação real ser confirmada, podendo registrar uma alteração que
não chegou a acontecer. Ver [10c](10c-crm-correios-normativos-diversos.md).

### 🔴 Aprovador de normativo interno hardcoded por nome de usuário; reabertura reseta só parte dos aprovadores
O fluxo de aprovação em 4 estágios (EL→EO→AT→AP) de Circulares/Boletins Normativos tem o aprovador
da etapa "Excelência Operacional" **hardcoded pelo nome de usuário `"ORLANDO"`** — mesmo antipadrão
de identidade hardcoded já visto em outros módulos desta Fase 2. Reabrir uma norma já aprovada só
reseta os aprovadores 1-5, não os 6-7. Um voto pendente pode mascarar uma rejeição anterior, e a
mensagem de rejeição de Boletim Normativo sempre exibe o texto "Circular Normativa", mesmo quando o
documento é um BN. Ver [10c](10c-crm-correios-normativos-diversos.md).

### 🟡 Importação de RPS cancelado dispara cancelamento automático da nota de serviço sem confirmação dedicada
Ao importar o retorno de um RPS marcado como cancelado pela prefeitura, o sistema chama
`CancNotaServ()` automaticamente, sem nenhuma tela de confirmação específica para esse caso — o
mesmo fluxo de importação em lote que atualiza NFS-e válidas também cancela notas de serviço sem
alçada dedicada. Ver [10b](10b-controle-st-nfse-piscofins-consignacao.md).

### 🟡 Cinco caminhos de código independentes arquivam ficha de assistência técnica, um deles sem log
Ao contrário do que a Fase 1 supunha (um único job batch), existem 5 caminhos de código
independentes que movem uma ficha de `EATEC` para `EATEC_R`: opção de menu manual, saída
automática de rua-D no WMS, emissão de NF (tipos DC/TA/OS) tanto isolada quanto via fluxo de PDC, e
duas ferramentas batch orientadas a CSV. O caminho de arquivamento via WMS no fluxo Oracle **nunca
chama `GeraLogAt()`**, ao contrário do equivalente legado DBF — perda de trilha de auditoria nesse
caminho específico. Ver [10a](10a-assistencia-tecnica-devolucao-fornecedor.md).

### 🟡 Sem segregação de funções na aprovação de orçamento de conserto
Qualquer usuário logado pode aprovar o orçamento de um conserto de assistência técnica
(`OrcamentoAT`) — não há verificação de alçada/perfil. Ver
[10a](10a-assistencia-tecnica-devolucao-fornecedor.md).

### 🟡 EXTPESQ: 4 novos problemas além dos já confirmados pela Fase 1
Além dos 4 bugs já documentados na Fase 1 (canal "U" nunca selecionável, lógica invertida do filtro
"Pesquisas Anteriores", `FVF` ignorado em tipos E/F, cursor `FRSAID` residual corrompendo
`DTENTREGA`), este levantamento encontrou mais 4: o filtro "Pesquisas Anteriores" é silenciosamente
ignorado para extrações de Lista de Casamento e CRM apesar de configurável na tela; a passagem de
serviços tipo F nunca registra descartes; o modo de consolidação de valor muda silenciosamente o
layout do CSV gerado; e um bug de renomeação de arquivo causa reprocessamento desnecessário. Ver
[10c](10c-crm-correios-normativos-diversos.md).

### 🟡 Distinção "TAC" vs. "HEX" esclarecida — são mecanismos completamente diferentes
Ao contrário do que a Fase 1 supunha (dois valores do mesmo tipo de exceção), `RHLIBTAC->TIPO="HEX"`
é um mecanismo totalmente distinto de `"TAC"` — autorização de hora extra (`TAC_LiberarHE`), não
uma variante de dispensa de ponto. Há também aprovação de hora extra pelo próprio funcionário sem
gate do gestor, dentro de uma janela de tolerância. Ver
[10d](10d-rh-ponto-eletronico-pontos-vendedor.md).

### 🟢 Confirmações e correções úteis
- **Algoritmo de cascata de `PISCOENT`** confirmado com exatamente 8 ramos, ordenados por
  especificidade decrescente (LINHA/PROD/TIPOMOV exatos vs. curinga "TT"); `SUFRAMA` nunca tem
  fallback curinga. Ver [10b](10b-controle-st-nfse-piscofins-consignacao.md).
- **Máquina de estados completa de `EATEC`** reconstruída: 11 valores de `AST_FICHA` e 25 códigos
  de evento `AEV_FICHA`, com motor único de transição (`GeraLogAT()`). Ver
  [10a](10a-assistencia-tecnica-devolucao-fornecedor.md).
- **`ETERCMOV->VES`** confirmado como o inverso de `ECADMOV->TFUNC` — não a mesma convenção de
  sinal. Ver [10b](10b-controle-st-nfse-piscofins-consignacao.md).
- **`EDADOSINP->MNSU`** na verdade guarda `FRSERV->GCERT` (certificado), não um NSU de pagamento
  como a Fase 1 supunha. Ver [10c](10c-crm-correios-normativos-diversos.md).
- **Campos `CAT*`/`CAP*` de `CARQNORMA`/`CNORMA`/`BNORMA` corrigidos**: `CAT*` é o nome do
  aprovador (não data/status), `CAP*` é o flag de aprovação (não o nome) — inversão do que a Fase 1
  havia inferido. Ver [10c](10c-crm-correios-normativos-diversos.md).

## O que isso significa para uma reescrita em Java

1. Decidir conscientemente se o sistema de pontos de campanha deve ser reconstruído do zero em
   Java (a lógica documentada em `mpoint.prg` está morta e o sucessor não tem controle real) — não
   há comportamento confiável a portar.
2. Corrigir a lacuna de checagem de saldo ao desenhar o débito de pontos no PDV — unificar os dois
   caminhos legados em um único fluxo com validação obrigatória.
3. Investigar a tabela `PDEVFICHAT` (não documentada na Fase 1) antes de assumir que o vínculo
   ficha técnica↔devolução de compra pode ser modelado como uma FK simples.
4. Modelar `STCONTROLE`-equivalente como um registro criado automaticamente a cada entrada com
   ICMS-ST, não apenas no momento da confirmação de pagamento — para que pendências sejam
   rastreáveis desde o início, corrigindo o comportamento do legado.
5. Garantir cobertura completa de auditoria em toda mutação de cliente na API de cadastro,
   corrigindo a lacuna do `LOG_CLI` legado.
6. Substituir o aprovador hardcoded por nome de usuário no fluxo de normativos por um papel/perfil
   configurável, e corrigir o reset parcial de aprovadores na reabertura.
7. Fazer, com prioridade, a varredura já recomendada em módulos anteriores por todos os pontos de
   controle de acesso hardcoded por nome de usuário — este módulo confirma mais dois casos
   (`"ORLANDO"` em normativos, e padrões similares já citados em `10a`).

## Metodologia (igual à dos módulos anteriores)
Leitura integral dos arquivos pequenos/médios; para as bibliotecas gigantes `ganlib1-6.prg`,
`gan_1.prg`/`gan_2.prg`/`gan_23f.prg`/`caixa_lib.prg`, grep de declarações de função e pontos de
escrita (`:=`, `replace`, `add_rec`, `rec_lock`) por palavras-chave do sub-tema, seguido de leitura
apenas do corpo das funções candidatas. Toda regra cita a fonte; toda dedução sem confirmação
explícita está marcada **[INFERÊNCIA]**. Cada documento termina com uma lista de pontos que
precisam de validação humana antes de qualquer reescrita.
