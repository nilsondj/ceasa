# Fase 2 — Regras de Negócio: Pedido de Compra a Fornecedor (JCOMP/JCADOC/JCADOCP) e Nota de Débito (JNDEB)

> Reconstruído lendo o corpo completo de `ger_nfdeb.prg`, `rnr_corpedcompra.prg`, `cor_fcarp_uf.prg`,
> `cor_item_uf.prg`, `inclui_serie_serv.prg`, `grava_serie_fatura_frete.prg` e `edifat.prg`
> (arquivos indicados no escopo desta análise), mais leitura pontual de funções de apoio em
> `ganlib2.prg`, `ganlib4.prg`, `ganlib5.prg` e `expirar_pedidos.prg` (citadas explicitamente onde
> usadas, para explicar o domínio de `OCSTATUS` e a impressão da Nota de Débito referenciados pelos
> arquivos do escopo). Complementa o levantamento de dados já feito em
> [data-model/08-financeiro-boletos-pagar-ocorrencias.md](../data-model/08-financeiro-boletos-pagar-ocorrencias.md),
> que já havia corrigido a nomenclatura enganosa de `JCOMP`/`JCADOC`/`JCADOCP` (não são boletos, são
> Pedido de Compra a fornecedor).

## Aviso de escopo — 4 dos 7 arquivos analisados NÃO pertencem a este sub-tema

Dos sete arquivos lidos por completo, apenas **`ger_nfdeb.prg`**, **`rnr_corpedcompra.prg`** e
**`edifat.prg`** têm relação real com Pedido de Compra a Fornecedor / Nota de Débito. Os outros
quatro foram lidos integralmente conforme solicitado, mas tratam de assuntos completamente
diferentes — provavelmente foram incluídos no escopo por engano (nomes de arquivo que sugerem
"correção de pedido" na leitura superficial, mas cujo "pedido" é *pedido de venda ao cliente*, não
*pedido de compra ao fornecedor*):

- **`cor_fcarp_uf.prg`** — corrige a tabela `FCARP_UF` (reserva/atendimento de itens de **pedido de
  venda ao cliente** em regime especial/cross-docking), recriando vínculos entre `TLOJFAT` (venda
  faturada), `FCARPED`/`FCARP_CP` (carrinho/itens do pedido de venda) e `FCARP_UF`. Nenhuma
  referência a `JCOMP`, `JCADOC`, `JCADOCP` ou `JNDEB` foi encontrada no arquivo. Não documentado
  aqui além desta nota. Fonte: `cor_fcarp_uf.prg` (arquivo inteiro).
- **`cor_item_uf.prg`** — corretor de itens de pedido de venda do "Regime Especial" (`FCARP_CP`/
  `FCARP_UF`), reprocessando pack/despack e reserva de estoque (`ReservaPro`, `PackPro`,
  `DesPackPro`). Mesma família de `cor_fcarp_uf.prg`, mesmo assunto (logística de saída ao
  cliente), sem relação com compras a fornecedor. Fonte: `cor_item_uf.prg` (arquivo inteiro).
- **`inclui_serie_serv.prg`** — tela interativa para atribuir manualmente uma série de talonário a
  uma Nota Fiscal de Serviço (`FRSERV`) e ao título de contas a receber correspondente (`TCREC`),
  quando a série não foi gravada automaticamente. É rotina de faturamento de serviço ao cliente
  (contas a **receber**), não tem relação com `JCOMP`/`JCADOC`/`JNDEB`. Fonte: `inclui_serie_serv.prg`
  (arquivo inteiro).
- **`grava_serie_fatura_frete.prg`** — rotina batch que numera a série de fatura de frete
  (`TFRETES`/`TCTP`/`TCONHEC`, conhecimentos de transporte cobrados de/para transportadoras),
  sincronizando o campo de série entre as três tabelas. É faturamento de frete/transporte, não
  Pedido de Compra nem Nota de Débito. Fonte: `grava_serie_fatura_frete.prg` (arquivo inteiro).

O restante deste documento cobre apenas os três arquivos realmente pertinentes.

---

## Fluxo de Pedido de Compra ao Fornecedor (JCADOC/JCOMP)

### Geração automática do pedido via EDI/ressuprimento (`edifat.prg`)

`edifat.prg` **não é, apesar do nome, uma rotina de "faturamento EDI"** — é o motor batch diário de
**geração automática de Pedido de Compra por ressuprimento** (cálculo de estoque mínimo/cobertura,
comparação com vendas médias e criação do pedido quando necessário). Roda por `wparam` que filtra
fornecedores por faixa de código (`edifat.prg:434-467`) e é disparado com controle de execução única
via `IsRunning("edifat.xhb "+wparam)` (`edifat.prg:97`).

**Cálculo da quantidade a comprar por produto/CD (`edifat.prg:120-186`, `990-1263`):**
1. Para cada `EDICPG` (parametrização de compra por produto+CD) com `goc` = verdadeiro (gera ordem de
   compra) e `gday>0`, calcula a média de vendas do período (`EDISVEN`) e grava
   `edicpg->gqtdpededi := ((nTotVenRup+nTotVen)/gdiasvenda) * gday` (`edifat.prg:160`).
2. Levanta o estoque atual do produto por filial (`ESTOQ`/`estoqloc`/`qloc`), somando disponível,
   demonstração, danificado, quebra, bloqueio 2, etc. A filial `"6V"` tem tratamento especial: soma
   quebra/dano/bloqueio da filial `"14"` como se fossem da própria "6V"
   (`edifat.prg:556-582`, comentário `CDEXTREMA - Req.87 - Tratar pedidos Just in Time`).
3. Cobertura desejada = `Max(gqtdpededi, gest_min)` (`edifat.prg:1091-1095`); quantidade a comprar
   (`nCalc`) = cobertura − (estoque atual + NF em trânsito − bloqueios/danos/demonstração/quebra)
   (`edifat.prg:1097-1104`).
4. Antes de gerar pedido novo, soma quanto já está pendente de receber em pedidos JCOMP abertos
   para o mesmo produto/filial (`nAReceber`, `edifat.prg:1133-1174`) — evita comprar em duplicidade.
5. Se `nCalc > nAReceber` e a diferença ≥ 1, grava/atualiza um registro pendente em `EDIFAT`
   (tabela de staging, chave lógica `TCOD+TPED+TTAB+TFIL`) que consolidará depois em um item de
   pedido de compra real. **[INFERÊNCIA]**: `EDIFAT` é claramente uma tabela de staging/fila de
   itens a comprar, não um documento fiscal — apesar do nome sugestivo de "faturamento EDI".

**Dois fluxos de geração de pedido são tratados separadamente na mesma execução**, com observação
literal gravada no cabeçalho (`OCOBS1`) para diferenciá-los:
- **"Pedidos Antecipados"** (`tmp2->punc == "AN"`) — reposição para atender pedidos de venda já
  reservados/carrinhos de cliente que ainda não foram comprados ao fornecedor
  (`edifat.prg:1446-1590`; `jcadoc->ocobs1 := "SISTEMA E.D.I. JUSTTIME ANTECIPADOS"`).
- **"Reposição de Estoque Mínimo"** (`tmp2->punc == "ES"`) — reposição pura de estoque mínimo/
  cobertura, sem pedido de cliente associado (`edifat.prg:1603-1740`;
  `jcadoc->ocobs1 := "SISTEMA E.D.I. JUSTTIME REPOSICAO QTDMIN"`), incluindo ajuste por
  sazonalidade (`f_Calc_Sazonalidade`, `edifat.prg:1614-1621`, `1993-2034`) que aplica um percentual
  de reajuste (`SUPPLY_SAZONAL.SZPERAJU`) quando a data de compra cai dentro de uma janela
  cadastrada (`SZDTINICMP`/`SZDTFIMCMP`) para aquele CD+produto.

**Criação efetiva do pedido (`edifat.prg:1454-1548`, replicado nos dois fluxos):**
- Número do pedido obtido de `PegaID("PEDCOMPRA")` — gerador de sequência centralizado
  (`edifat.prg:1448`, `1552`, `1608`, `1703`).
- Cada item é inserido em `JCOMP` com `pusar := "S"`, `pautor := "SISTEMA"`, `punc := "PC"` e
  `pcpgto`/`ptx`/`paliqipi`/`paliqicm`/`pfret` copiados da parametrização `EDICPG` daquele
  produto+CD. `PDTPREV` (item "antecipado") é gravado como `dDtProc+1` — previsão de entrega no dia
  seguinte (`edifat.prg:1472`).
- Um pedido é **fracionado em "folhas" de 16 itens cada** (`nSequencia>16 → ++nFolha`,
  `edifat.prg:1521-1524`, `1673-1676`) — confirma a interpretação de `OCTFL`/`PPEDFL` no data-model
  como "total de folhas do pedido" [inferência anterior agora confirmada pelo código: o limite
  concreto é **16 itens por folha**]. Quando a folha estoura 99 (`nFolha>99`), o pedido corrente é
  fechado (grava `JCADOC`) e um **novo número de pedido** é obtido — ou seja, o limite prático por
  pedido é de até 99 folhas × 16 itens = 1584 itens antes de precisar abrir um novo `OCPED`.
- Cabeçalho `JCADOC` gravado com aprovação **automática e não humana**: `OCAPROV1 := "EDI"`,
  `OCAPROV2 := "SISTEMA"`, `OCAPROV3 := "GAN"`, `OCUSER := "SISTEMA"`, `OCJIT := "S"` (indicador
  Just-In-Time), `OCTIP := 2`, `OCCOMP := "V000001"` (valor fixo hardcoded — significado exato não
  confirmado no código grepado) (`edifat.prg:1527-1549`, `1566-1588`, `1679-1700`, `1717-1738`).
  **[INFERÊNCIA]**: por serem gerados 100% por sistema, esses pedidos nunca passam pelo fluxo de
  aprovação manual em 3 níveis (`OCAPROV1/2/3` como campos de alçada humana) documentado no
  data-model — aqui os três campos são preenchidos com valores fixos que representam "aprovação
  automática do robô EDI".
- Logo após gravar `JCADOC`, a função `EDI_StatusPedido(nFir, nNumped, 'jcadoc', APROVADO_PARA_ENVIO_AO_FORNECEDOR)`
  é chamada (`edifat.prg:1550`, `1589`, `1701`, `1739`) — grava `OCSTATUS := 2` e loga a transição
  (ver seção de status abaixo).
- Ao final, `edigarq(0, dDtProc)` (`edifat.prg:1743`, implementada em `ganlib2.prg:15235`) gera o
  **arquivo-texto físico de EDI** (`cArqDest`, em `xhbdefault()+"papel/"+arqSai...txt`) que é o
  artefato realmente "exportado" para o fornecedor — confirma que a troca com o fornecedor é feita
  hoje por **arquivo texto posicional gerado em disco**, não por chamada de API em tempo real
  (ver seção "EDI de Faturamento" abaixo para detalhe de layout/conteúdo).
- Um e-mail interno de acompanhamento também é gerado e enviado (`cArqEmail`/`hmail`,
  `edifat.prg:1360-1368`, `1812-1953`), com relatório de cálculo de ressuprimento por CD/fornecedor
  e lista "Produtos com/sem Ordem de Compra". Destinatários de produção: lista fixa derivada de
  `Regua("_MAILEDIFAT_TESTE")` + `"@br.ibm.com"`, mais o endereço hardcoded
  `"pnarchi@br.ibm.com"` (`edifat.prg:1934-1953`) — **[INFERÊNCIA]**: aparenta ser resquício de
  suporte terceirizado (IBM) do sistema, mantido mesmo em produção; merece validação humana antes
  de portar para o sistema novo (pode ser destinatário obsoleto).

Fonte: `edifat.prg` (arquivo inteiro, 2034 linhas).

### Domínio de `JCADOC.OCSTATUS` (confirmado via `expirar_pedidos.prg` e `ganlib2.prg`)

O comentário de cabeçalho de `expirar_pedidos.prg:45-53` documenta explicitamente o domínio completo
de status do pedido de compra, replicado também como comentário em `ganlib2.prg:60726-60733` dentro
de `EDI_StatusPedido()`:

| Valor | Significado |
|---|---|
| 1 | `PENDENTE_APROVACAO` |
| 2 | `APROVADO_PARA_ENVIO_AO_FORNECEDOR` |
| 3 | `ENVIADO_AO_FORNECEDOR` |
| 4 | `RECEBIDO_PELO_FORNECEDOR` |
| 5 | `ENTREGUE_PARCIALMENTE` |
| 6 | `ENTREGUE_POR_COMPLETO` |
| 7 | `EXPIRADO` |
| 8 | `CANCELADO` |
| 99 | (status "antigo"/legado — tratado como caso especial, nunca reescrito) |

Isso substitui a marcação de "valores 1..9 não mapeados" que constava como observação pendente no
data-model (`08-financeiro-boletos-pagar-ocorrencias.md`) — **o domínio de 1 a 8 agora está
confirmado por comentário explícito do próprio código-fonte**, incluindo o caso especial 99.

A transição de status é centralizada em `EDI_StatusPedido(nEmpresa, nPedido, cAliasCabPed,
nStatusNovo)` (`ganlib2.prg:60702-60752`), que:
- Ignora pedidos com `OCSTATUS == 99` sem alterar nada (`ganlib2.prg:60712-60713`) — proteção
  explícita para não "quebrar o fluxo dos antigos" (comentário do autor, linha 60711).
- Só grava se o novo status for diferente do atual **e** o atual não for 99.
- Grava a transição em uma tabela de auditoria dedicada `LOG_ST_PEDIDO` (`EMPRESA, PEDIDO, ST_ANTE,
  ST_ATUA, DATA_ATUA, HORA_ATUA, USUARIO`) — **[INFERÊNCIA]**: tabela de log não documentada no
  data-model consultado; recomenda-se adicioná-la em levantamento futuro, pois é a fonte de verdade
  para "quanto tempo o pedido ficou em cada status", usada por `expirar_pedidos.prg` via
  `Log_Status_Pedido()`.

Fonte: `expirar_pedidos.prg:1-53` (cabeçalho) e `ganlib2.prg:60702-60752` — ambos fora do escopo de
leitura obrigatória desta tarefa, mas citados por serem chamados diretamente de dentro de
`edifat.prg` (`EDI_StatusPedido`) e por explicarem o domínio de `OCSTATUS` referenciado em
`rnr_corpedcompra.prg`.

### Expiração automática de pedidos não atendidos (contexto de apoio, `expirar_pedidos.prg`)

Embora fora do escopo estrito de leitura, `expirar_pedidos.prg` é o complemento natural do fluxo
criado por `edifat.prg` e explica o que acontece quando o fornecedor não responde. Chamado por rotina
batch (`ExpirarPedidosNaoAtendidos`), aplica prazos por fornecedor vindos de uma tabela
`LIMITE_PEDFOR` (colunas: `AG_APROV`, `AG_ENVIO`, `AG_OR`, `P_MX_DT_OR`, `P_ULT_REC`, `P_NF_LIB`,
`P_NF_AGE`, `COD_FOR`) — **[INFERÊNCIA de nomes de campo, não confirmada por DDL]**:
- Pedidos com `OCSTATUS $ "678"` (entregue completo, expirado, cancelado) são ignorados — já em
  estado final (`expirar_pedidos.prg:151-154`).
- `OCSTATUS == 1` (`PENDENTE_APROVACAO`): se decorridos mais de `AG_APROV` dias desde a última
  mudança de status, expira **todos os itens e o pedido inteiro** incondicionalmente
  (`expirar_pedidos.prg:184-210`).
- `OCSTATUS == 2` (`APROVADO_PARA_ENVIO_AO_FORNECEDOR`): após `AG_ENVIO` dias, só expira item a item
  se **não existir NF vinculada** que impeça a expiração (`VerificaNotasFiscais()`); se algum item
  não puder expirar, o pedido inteiro fica bloqueado de expirar (`lExpirarPedido := .F.`)
  (`expirar_pedidos.prg:212-273`).
- `OCSTATUS == 3` (`ENVIADO_AO_FORNECEDOR`): mesma lógica de `AG_OR` dias e verificação de NF, mas
  interrompe o laço (`Exit`) assim que encontra um item que não pode expirar — pedido é tudo ou nada
  (`expirar_pedidos.prg:275-329`).

Isso confirma e detalha a rotina já citada no data-model
(`08-financeiro-boletos-pagar-ocorrencias.md`, seção JCOMP: "rotina batch que expira itens de pedido
vencidos"). Fonte: `expirar_pedidos.prg:1-329`.

### O que acontece quando a mercadoria chega — vínculo com nota de entrada

Nenhum dos três arquivos do escopo real (`ger_nfdeb.prg`, `rnr_corpedcompra.prg`, `edifat.prg`)
contém a lógica de baixa de quantidade recebida (`PQTEREC1..5`) a partir da nota fiscal de entrada —
essa lógica está em rotinas fora do escopo desta tarefa (`cor_entr_oc.prg`, `cor_est_oc.prg`,
`cor_oc.prg`, já citadas no data-model, e a liberação de NF de entrada `ENTLIB`/`DETENTLIB`, também
referenciadas em `expirar_pedidos.prg:99-100` apenas como tabelas abertas para consulta, sem lógica
de negócio lida). **[INFERÊNCIA, não confirmada nesta leitura]**: o vínculo pedido→recebimento
provavelmente ocorre via seek em `JCOMP` por `PCOD`+pedido no momento da digitação/importação da NF
de entrada, incrementando `PQTEREC1..5` e comparando com `PQTELOC1..5`/`PQTE` para decidir
`PATEND`. Recomenda-se leitura dedicada de `cor_entr_oc.prg`/`cor_est_oc.prg`/`cor_oc.prg` em uma
tarefa futura para fechar esse ponto — está fora do que foi lido aqui.

---

## Correção de Pedido de Compra (`rnr_corpedcompra.prg`)

Este corretor pontual está **totalmente desativado** — o corpo inteiro da função `rnr_corpedcompra()`
está comentado (`/* ... */`, `rnr_corpedcompra.prg:32-124`), com apenas o comentário de cabeçalho e
um `Return nil` ativos. O comentário de desativação cita explicitamente o motivo:
`//RFS36907 - MIGRACAO JCOMP - EDUARDO SARAGIOTTO - 30/09/19` — a rotina foi desligada durante o
projeto de migração de `JCOMP` para Oracle e nunca reativada.

**O bug que a rotina corrigia (documentado no cabeçalho do arquivo, `rnr_corpedcompra.prg:1-16`):**
> *"Este corretor tem a finalidade de corrigir pedidos de compra que tiveram suas quantidades
> alteradas pela emissão de NF DC. A emissão estava somando a quantidade devolvida à quantidade
> pedida aumentando a quantidade originalmente pedida. A correção implica em colocar a quantidade
> do pedido igual à quantidade recebida e subtraindo da quantidade recebida a diferença entre
> pedida+devolvida−recebida."*
(Autor: Roberto N. Ribeiro, 08/05/2012, referência de chamado `PBI700000232629`.)

Ou seja: havia (em 2012) um defeito onde a emissão de **NF de Devolução ao Fornecedor ("NF DC")**
incrementava incorretamente `JCOMP.PQTE` (quantidade pedida) em vez de apenas ajustar a quantidade
recebida/devolvida, inflando artificialmente o pedido original. A correção, quando ativa, buscava
`JCADOC` com `OCSTATUS == 99` (pedidos "antigos"/sem status corrente — o mesmo valor 99 tratado como
caso especial em `EDI_StatusPedido`), `OCDT < Date()-120` e `!OCATEND` (não atendido) e, para cada
item com `PQTELOC1 > PQTEREC1 > 0`, recalculava:
```
nQteAux       := PQTELOC1 - PQTEREC1
PQTE          := PQTEREC1        (novo)
PQTELOC1      := PQTEREC1        (novo)
PQTEREC1      := PQTEREC1 - nQteAux
PATEND        := .T.
```
e marcava o cabeçalho `JCADOC.OCATEND := .T.` (`rnr_corpedcompra.prg:98-109`).

**Estado atual**: código morto, mantido apenas como referência histórica. Não deve ser portado como
regra ativa para o sistema novo — é um corretor pontual de um bug específico de 2012, não uma regra
de negócio permanente. Se o bug de origem (NF DC somando errado na quantidade pedida) ainda existir
no fluxo atual de devolução ao fornecedor, isso precisa ser investigado separadamente (fora do
escopo desta leitura — a rotina de emissão de "NF DC" não estava entre os arquivos lidos).

Fonte: `rnr_corpedcompra.prg` (arquivo inteiro, incluindo bloco de código comentado).

---

## Nota de Débito (JNDEB) — geração automática de rebate/verba (`ger_nfdeb.prg`)

`ger_nfdeb.prg` é uma rotina **batch diária** (`Function main`, sem parâmetros) que gera Notas de
Débito automaticamente a partir de campanhas de rebate de fornecedor encerradas, registradas na
tabela `ECREBPOS` (ficha de rebate por produto/fornecedor). Não há tela interativa — é 100%
automático, incluindo aprovação (não existe conceito de aprovação humana nesta rotina: a ND nasce
já pronta para impressão/cobrança).

### Critério de seleção da campanha de rebate a faturar (`ger_nfdeb.prg:80-92`)

Uma ficha de rebate (`ECREBPOS`, posicionada pela ordem 4 = "final da campanha") gera Nota de Débito
quando **todas** as condições abaixo são verdadeiras:
- `ret_stsreb(efichareb) == "F"` — status "Finalizado" retornado por função de apoio (não lida neste
  escopo);
- `equant_us > 0` — houve quantidade efetivamente utilizada da campanha;
- `EDTFIM < Date()` — a campanha já encerrou (data-fim no passado);
- `enotadeb == 0` — ainda não foi gerada Nota de Débito para esta ficha (controle de idempotência).

### Dois tipos de Nota de Débito gerados, dependendo do fornecedor (`ger_nfdeb.prg:94-116`)

A função `pesq_forn_acordo(ecrebpos->efornec)` (não lida neste escopo) decide o tipo:
- **Fornecedor com "acordo comercial" ativo** → `JTIPO := "MD"`, condição de pagamento `JCPG := "02"`
  — comentário do próprio código: *"fornecedor com acordo comercial deve emitir nota de débito do
  tipo DF"* (o comentário cita "DF" mas o código efetivamente grava `"MD"` — **inconsistência entre
  comentário e código, sinalizar para validação humana**; referência de mudança
  `RFS36835 - REQ.01 - HERMAN - 28-05-2019`).
- **Fornecedor sem acordo comercial** → `JTIPO := "VR"` (provavelmente "Verba"), `JCPG := "01"`.

Em ambos os casos, o banco/agência/conta de depósito são copiados da tabela de condições de
pagamento `JND_CPG` (`gbanco`/`gagencia`/`gconta`) de acordo com o `JCPG` escolhido
(`ger_nfdeb.prg:100-115`).

### Campos gravados na ND (`ger_nfdeb.prg:120-163`)

- `JNUMERO` obtido de `PegaId("NOTADEBITO","00")` — gerador de sequência dedicado.
- `JDTVNCTO := Date() + IIf(cTipoND="VR", 30, 60)` — **prazo de vencimento diferenciado por tipo**:
  30 dias para "VR" (verba comum), 60 dias para os demais tipos (`MD`/`DF`, acordo comercial).
- `JMANUAL := .F.` — marca explicitamente que a ND foi gerada por sistema, não digitada manualmente.
- `JREBATE := ecrebpos->efichareb` — vínculo direto com a ficha de rebate de origem.
- `JLIN := mat->mlinha` — linha de produto do item que originou o rebate.
- `JSUBCOD := IIf(cTipoND="VR","1","")` — subcódigo de classificação só é preenchido para o tipo
  "VR".
- Suporte dual DBF/Oracle: se `IsTableOracle("jndeb")`, insere via `Query()` parametrizado com
  `INSERT INTO jndeb (...)`; senão usa `add_rec()`/`REPLACE` no DBF nativo — mesmo padrão de
  convivência dual-write visto em outras rotinas do sistema durante a migração RFS36907.

### Item/complemento da ND (`JNDEBCP`, `ger_nfdeb.prg:199-231`)

Cada ND gerada por esta rotina cria exatamente **um item** em `JNDEBCP` (`cItem := 1`, `cqtd := 1`,
`cunit := nValor` = valor total da ND) com uma descrição de até 5 linhas (`cdescr1..5`) que resume a
campanha de rebate:
```
cObs1 := <código do produto> + " " + <descrição do produto>
cObs2 := "Inicio:" + <data início campanha> + " Final:" + <data fim campanha>
cObs3 := "Quantidade Utilizada:" + <equant_us>
cObs4 := "Valor Unitario      :" + <evbunre>
cObs5 := "Saldo:" + <(equant - equant_us) * evbunre>   (só se sobra > 0)
```
Exceção: quando o tipo é `"DF"`, `"MD"` ou `"R2"` (comentário: *"PCR Cancelamentos"*), a descrição é
simplesmente fixa **`"ACORDO COMERCIAL"`**, sem o detalhamento de produto/quantidade
(`ger_nfdeb.prg:167-197`).

### Vínculo de volta com a ficha de rebate e valor calculado

`nValor := ecrebpos->EVBUNRE * ecrebpos->equant_us` (`ger_nfdeb.prg:85`) — valor unitário de
rebate × quantidade utilizada. Um comentário do próprio código mostra que a fórmula já mudou antes:
a linha anterior `nValor := ecrebpos->evrunit*ecrebpos->equant_us` está comentada com a referência
`// SR6054777`, evidenciando correção histórica de campo errado (`EVRUNIT` → `EVBUNRE`).
Após gerar a ND, `ECREBPOS->ENOTADEB` é atualizado com o número da ND recém-criada, fechando o ciclo
de idempotência (`ger_nfdeb.prg:233-245`).

### Impressão e notificação (`ger_nfdeb.prg:246-297`)

Após gravar a ND, a rotina chama `ImprimeANotaDeDebito(.T., aEmails, cMens)` (implementada em
`ganlib4.prg:35061`, função compartilhada) para **cada** ND gerada, individualmente. Essa função:
- Monta o corpo impresso a partir de `JNDEB`+`JNDEBTP` (descrição do tipo) + `SCADGER` (dados do
  fornecedor: razão social, endereço, CNPJ, IE) + `SCADCID` (cidade/UF) + `JND_CPG` (descrição da
  condição de pagamento) + os itens de `JNDEBCP` (`ganlib4.prg:35084-35187`).
- Envia por e-mail para uma lista que inclui sempre um endereço fixo de responsável
  (`enlayc@fastshop.com.br` em ambiente de teste, `reginaps@fastshop.com.br` em produção —
  `ger_nfdeb.prg:74-78`) mais, se em produção, o e-mail do usuário que originalmente incluiu a ficha
  de rebate (`ecrebpos->EUSR_INCL`, resolvido via `GANSENHA`→`SCADGERC->EEMAIL`,
  `ger_nfdeb.prg:250-256`).
- A mensagem de acompanhamento diz literalmente **`"Gerada por sistema automatico"`** em produção, ou
  **`"AMBIENTE DE TESTES - Gerada por sistema automatico"`** fora de produção
  (`ger_nfdeb.prg:262-266`) — uma linha anterior comentada mostra que já existiu uma mensagem de
  teste mais explícita: `//cMens := "ESTE E UM TESTE DE ENVIO AUTOMATICO, CONFERIR SE A NOTA NAO FOI
  FATURADA MESMO E SE E DE SUA RESPONSABILIDADE"` (`ger_nfdeb.prg:260`) — evidência de que o autor
  já teve receio de notas de teste sendo confundidas com notas reais.

Ao final da execução completa (todas as fichas do dia), dois e-mails-resumo adicionais são enviados:
1. Para o mesmo `cEmailResp`: lista tabular de todas as NDs geradas no dia (`"Notas de Debito Geradas
   DIA:" + data`, `ger_nfdeb.prg:280`).
2. Apenas em produção, para uma lista fixa de grupos de distribuição corporativos —
   `.GTE_PRODU`, `.G.REGIONA`, `.GTE_LOJAS`, `.SUB_LOJAS`, `.NOVOS NEG`, `.MTZ_ECOM`, `.MTZ_CORP`,
   `.GESTAO_CL` (`ger_nfdeb.prg:284-291`) — assunto `"CAMPANHAS REBATE POS ENCERRADAS:" + data`, com
   detalhe por fornecedor/ficha/produto/quantidade total/quantidade usada/data fim
   (`ger_nfdeb.prg:293-297`). **[INFERÊNCIA]**: nomes de grupo truncados em 10 caracteres sugerem
   listas de distribuição de e-mail corporativas pré-cadastradas (Outlook/Exchange), não endereços
   individuais.

### Fluxo de aprovação da Nota de Débito — não presente neste arquivo

`ger_nfdeb.prg` **não grava** `JAPROVADA`/`JDTAPROVA`/`JUSRAPROVA` (campos de aprovação documentados
no data-model) — a ND nasce sem passar por aprovação nesta rotina automática. **[INFERÊNCIA]**: o
fluxo de aprovação manual de ND (campos `JAPROVADA`, `JUSRAPROVA`, etc., e o processo de baixa via
`baixa_nd.prg`) provavelmente se aplica a notas de débito lançadas manualmente (`JMANUAL := .T.`) via
telas em `gan_467.prg`, não às geradas automaticamente por rebate encerrado — mas isso não foi
confirmado nesta leitura, pois `gan_467.prg` e `baixa_nd.prg` estão fora do escopo lido. Recomenda-se
leitura dedicada dessas rotinas antes de decidir se o sistema novo deve ou não exigir aprovação para
ND geradas automaticamente por rebate.

Fonte: `ger_nfdeb.prg` (arquivo inteiro, 313 linhas) e `ganlib4.prg:35061-35187` (função de impressão
compartilhada, chamada diretamente por `ger_nfdeb.prg:268`).

---

## EDI de Faturamento — o que é efetivamente trocado com o fornecedor

Apesar do nome do arquivo (`edifat.prg` = "EDI Faturamento"), a leitura completa mostra que o
"EDI" aqui é **unidirecional e assíncrono baseado em arquivo texto**, não uma troca eletrônica de
documentos fiscais em tempo real:

1. O sistema GAN **calcula internamente** a necessidade de compra (ressuprimento) e monta o pedido em
   `JCADOC`/`JCOMP`, sem qualquer interação com o fornecedor nesta etapa.
2. Ao final, `edigarq()` (`ganlib2.prg:15235`) **grava um arquivo `.txt` em disco**
   (`xhbdefault()+"papel/"+<código do arquivo de saída do fornecedor>+<data ou nº pedido>.txt`) —
   este é o artefato que representa o "EDI enviado ao fornecedor". O layout de cada linha inclui
   código de barras do produto (`ECADBAR`/`EPREEAN`), CNPJ do fornecedor (`SCADGER->RCGC`), EAN do
   fornecedor e do Fast Shop, setor de armazém (`ecadarea`/`efhprod`, mapeado para
   `"LB"`/`"LV"`/`"LM"` — provavelmente Linha Branca/Vermelha/Marrom, **[INFERÊNCIA]**), quantidade e
   data prevista. **[INFERÊNCIA]**: o layout exato campo-a-campo do arquivo não foi extraído por
   completo (função `edigarq` é grande e não estava no escopo de leitura obrigatória desta tarefa);
   recomenda-se leitura dedicada de `ganlib2.prg:15235` até o próximo `Return` caso o layout exato
   precise ser replicado no sistema novo.
3. Uma variante da mesma função (`cTpPed $ "AD"`, "pedido Alterado"/"Deletado" — comentário
   `DMND0001707 - eSales Neogrid - Order Change`, `ganlib2.prg:15250-15343`) permite gerar o mesmo
   tipo de arquivo para **alterações pontuais em um pedido já existente**, reconsultando `JCOMP`/
   `JCADOC` por número de pedido em vez de por data — evidência de uma integração mais recente
   (2025) com a plataforma **Neogrid** para "Order Change" (alteração de pedido eletrônica),
   adicionada por cima do mecanismo antigo de arquivo por data.
4. Não há, nos arquivos lidos, nenhuma rotina de **recebimento/importação** da resposta do
   fornecedor dentro de `edifat.prg` — a atualização de `JCOMP.PDTPREV`/`PQTE` a partir da resposta
   do fornecedor está, segundo o data-model já existente, em `ediimp.prg` (fora do escopo desta
   leitura). Ou seja, **`edifat.prg` gera** o pedido/arquivo; **`ediimp.prg`** (não lido aqui)
   **consome** a resposta.

### Regras de roteamento por fornecedor (`wparam`, `edifat.prg:434-461`)

Quando a rotina é chamada com um parâmetro não vazio, os fornecedores são roteados para uma de 12
"filas" de processamento (`01` a `12`) por faixa de código/prefixo (`CODFOR`), por exemplo:
prefixos `D`,`E`,`L`,`M` ou `F102` → fila `"01"`; prefixos `F00`/`F966` → `"02"`; prefixos
`B`/`F100`/`F101` → `"03"`; etc., com um `OTHER → "12"` para qualquer fornecedor não mapeado
explicitamente. **[INFERÊNCIA]**: esse particionamento por `wparam` existe para permitir rodar o
batch em paralelo (várias instâncias, uma por faixa), não é uma regra de negócio de classificação de
fornecedor — é puramente operacional/performance. Confirmar antes de portar essa lógica 1:1: no
sistema novo, paralelismo deveria ser tratado na camada de infraestrutura/orquestração, não
replicando esta tabela de prefixos hardcoded.

### Filtro de elegibilidade do item para virar pedido (`edifat.prg:516-687`, `1276-1337`)

Um item só é considerado para EDI se, simultaneamente:
- pertence a um fabricante configurado em `EDIGERCP` para aquele executor/configuração
  (`ediger->executor`/`ediger->codconf`);
- a linha de produto do item está dentro de `ediger->linha` (ou o filtro de linha está vazio =
  aceita todas) **e** o tipo do produto está dentro de `ediger->tipo` **e não** dentro de
  `ediger->tipoexc` (lista de exclusão) — filtro de inclusão e exclusão simultâneos;
- o produto tem código de barras cadastrado (`ECADBAR` **ou** `EPREEAN`, `edifat.prg:1282-1286`,
  `1361-1365`) — mensagem implícita: **produto sem EAN cadastrado nunca gera pedido automático via
  EDI**, mesmo que precise de reposição (fica acumulado no `tmp2` sem código de barras, sem nunca
  virar `JCOMP`, `edifat.prg:1310-1315`, `1391-1396`) — regra de negócio importante para o sistema
  novo: cadastro de EAN é pré-requisito bloqueante para compra automática.
- o fornecedor da parametrização (`edicpg->gforn`) bate exatamente com o fornecedor da execução
  corrente (`ediger->codfor`) — um mesmo produto pode ter fornecedores diferentes configurados, e
  só o que bate é comprado nesta execução.

Fonte: `edifat.prg` (arquivo inteiro) e `ganlib2.prg:15235-15394` (função `edigarq`, lida
parcialmente — cabeçalho e montagem inicial do arquivo).

---

## Mensagens de erro/alerta literais encontradas nos arquivos do escopo

| Arquivo | Linha | Mensagem literal | Contexto |
|---|---|---|---|
| `inclui_serie_serv.prg` | 162 | `"Serie " + cSerie + " atribuida com sucesso"` (título `"M E N S A G E M"`) | Série atribuída à NF de serviço com sucesso |
| `inclui_serie_serv.prg` | 165 | `"NF de servico informada ja possui serie"` (título `"V E R I F I Q U E"`) | Tentativa de atribuir série a NF que já tem |
| `inclui_serie_serv.prg` | 169 | `"Operacao cancelada"` (título `"M E N S A G E M"`) | Usuário respondeu "não" à confirmação |
| `inclui_serie_serv.prg` | 173 | `"Dados incompatives, nao foi possivel localizar uma serie p/ NF informada"` (título `"A T E N C A O"`) | Não foi possível determinar série (nem por `FRSAID`, nem por `FCPED_CP`) |
| `inclui_serie_serv.prg` | 76 | `"NF de servico nao localizada, favor informe o numerdo do pedido:"` (sic, "numerdo") | Pede o número do pedido manualmente quando a NF não é achada por cliente |
| `inclui_serie_serv.prg` | 188 | `"Codigo do cliente e' obrigatorio"` | Validação de campo obrigatório na tela |
| `inclui_serie_serv.prg` | 190 | `"Codigo do cliente nao localizado"` | Cliente não encontrado em `SCADGER` |
| `ger_nfdeb.prg` | 263/265 | `"Gerada por sistema automatico"` / `"AMBIENTE DE TESTES - Gerada por sistema automatico"` | Mensagem de acompanhamento anexada à impressão/e-mail de cada ND |
| `ger_nfdeb.prg` (comentado) | 260 | `"ESTE E UM TESTE DE ENVIO AUTOMATICO, CONFERIR SE A NOTA NAO FOI FATURADA MESMO E SE E DE SUA RESPONSABILIDADE"` | Mensagem de teste anterior, hoje desativada por comentário |

Observação: `edifat.prg` e `rnr_corpedcompra.prg` são rotinas 100% batch/servidor (sem tela
interativa) e não emitem `MyAlert`/mensagens ao usuário — toda comunicação de erro/status ocorre via
log (`LogTxt`, `MsgRotinas`) ou e-mail, não via caixa de diálogo. Nenhum texto de erro fatal
específico (tipo "não é possível X") foi encontrado nesses dois arquivos além das mensagens de
progresso (`MsgRotinas("Calculando a quantidade solicitada pelo comprador...")` etc., que são
apenas indicadores de progresso em tela de log, não regras de negócio).

---

## Comentários de autor que revelam contexto, dúvida ou bug conhecido

- `rnr_corpedcompra.prg:1-13` — cabeçalho descreve um bug real de produção (NF de devolução inflando
  quantidade pedida), com número de chamado (`PBI700000232629`) e autor/data — mas a correção está
  **desativada desde 2019** por causa da migração para Oracle, sem indicação de que o bug de origem
  tenha sido corrigido na fonte (na emissão da "NF DC"). **Precisa validação humana**: confirmar se
  o defeito original ainda ocorre no fluxo atual de devolução ao fornecedor.
- `ger_nfdeb.prg:98` — comentário diz *"fornecedor com acordo comercial deve emitir nota de débito do
  tipo DF"*, mas o código grava `cTipoND := "MD"` na linha seguinte. **Divergência comentário vs.
  código** — precisa validação humana sobre qual é o tipo correto (`MD` ou `DF`) antes de portar
  essa regra para Java, pois o data-model já documentado cita `JTIPO` com valores `FI`/`VP`/`ZZ`
  observados em outros arquivos — nenhum desses bate com `MD` nem `DF`, sugerindo que o dicionário de
  tipos de ND é maior do que o levantado até agora.
- `ger_nfdeb.prg:84-85` — linha antiga comentada (`nValor := ecrebpos->evrunit*ecrebpos->equant_us //
  SR6054777`) mostra que o campo de valor unitário usado no cálculo do rebate já mudou uma vez
  (`EVRUNIT` → `EVBUNRE`) por correção de chamado — indício de que o cálculo de valor de rebate já
  teve bug de campo errado no passado; validar se `EVBUNRE` é de fato o campo correto atualmente.
- `edifat.prg:1433` (comentado) — `// nNumped := PegaID("PEDCOMPRA")   //SR7653511` foi substituído
  por uma lógica de "só pega novo número quando realmente for gravar o primeiro item"
  (`lNovo_pedido_ok`, `edifat.prg:1435, 1447-1450, 1606-1610`) — **[INFERÊNCIA]**: correção para
  evitar números de pedido "furados" (reservados via `PegaID` mas nunca usados) quando não há itens
  elegíveis naquele dia/CD; confirma que `PegaID` incrementa um contador persistente mesmo se o
  pedido acabar não sendo gravado, motivando esse cuidado.
- `edifat.prg:362-369` e múltiplos outros pontos marcados `CDEXTREMA - Req.87 - Tratar pedidos Just
  in Time - Herman - 2020` — tratamento especial da filial `"6V"` sendo redirecionada para consumir
  saldo/danificado/quebra da filial `"14"`. É uma regra de negócio genuína (não bug), mas
  **fortemente hardcoded por sigla de filial** (`"6V"`, `"14"`) espalhada por dezenas de pontos do
  arquivo — candidata forte a virar configuração/parametrização explícita no sistema novo em vez de
  literais de filial no código.
- `edifat.prg:1948` — `adest := {"pnarchi@br.ibm.com"}` sobrescreve incondicionalmente a lista de
  destinatários calculada logo antes (linhas 1935-1945), tornando o cálculo anterior morto/sem
  efeito — **provável esquecimento de código de debug/teste deixado ativo em produção**. Precisa
  validação humana: o e-mail de ressuprimento diário hoje provavelmente só chega a esse endereço
  fixo, não aos destinatários "corretos" calculados por `_MAILEDIFAT_TESTE`/`LOGNAME`.

---

## Resumo para quem for reimplementar em Java

1. **Geração de pedido de compra é 100% automática hoje** (via `edifat.prg`), sem aprovação humana —
   os campos de aprovação em 3 níveis (`OCAPROV1/2/3`) existem no schema mas, neste fluxo, são
   preenchidos com valores fixos ("EDI"/"SISTEMA"/"GAN"). Se o sistema novo deve introduzir aprovação
   humana real para pedidos automáticos, isso é uma **mudança de processo**, não uma simples
   portabilidade de regra.
2. O domínio de `OCSTATUS` (1 a 8, listado acima) deve virar um `enum` explícito no sistema novo — a
   transição é centralizada hoje em uma única função (`EDI_StatusPedido`) que também audita em
   `LOG_ST_PEDIDO`; replicar esse padrão (state machine auditada) é recomendado.
3. Limite de **16 itens por folha / 99 folhas por pedido** (`OCTFL`/`PPEDFL`) é uma restrição de
   layout legado (provavelmente herdada de formulário impresso Clipper) — avaliar se ainda faz
   sentido no sistema novo ou se pode virar um pedido único sem paginação artificial.
4. Nota de Débito automática por rebate (`ger_nfdeb.prg`) não tem aprovação nem revisão humana antes
   do envio ao fornecedor — a mensagem "Gerada por sistema automatico" é a única "revisão". Validar
   com o time de negócio se isso é aceitável no sistema novo ou se deveria exigir aprovação, dado que
   gera obrigação financeira (cobrança) automática contra o fornecedor.
5. Divergência de tipo de ND (`"DF"` no comentário vs. `"MD"` no código) e o dicionário incompleto de
   `JTIPO` (`FI`, `VP`, `ZZ`, `MD`, `VR`, `R2` vistos até agora em diferentes arquivos) precisam de um
   levantamento consolidado de `JNDEBTP` antes de modelar o enum de tipos de ND em Java.
6. O "EDI" é hoje um arquivo texto gerado em disco (`edigarq`), consumido depois por outra rotina
   (`ediimp.prg`, não lida nesta tarefa) — não é uma API. Se o sistema novo for integrar com
   fornecedores/Neogrid via API real, isso é uma re-arquitetura, não uma portabilidade direta do
   protocolo de arquivo.
7. Os quatro arquivos fora de escopo real (`cor_fcarp_uf.prg`, `cor_item_uf.prg`,
   `inclui_serie_serv.prg`, `grava_serie_fatura_frete.prg`) tratam de logística de pedido de venda e
   faturamento de serviço/frete — se esses assuntos também precisam ser documentados para a
   reescrita, é necessário abrir uma tarefa de levantamento separada e específica para eles; não
   foram cobertos em profundidade de regra de negócio aqui (apenas identificados e descartados deste
   sub-tema).
