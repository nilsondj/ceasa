# Conferência de Recebimento, Cidade/Corte de Entrega, Pedido Digital "Terra" e Pré-Romaneio

> Reconstruído por engenharia reversa do código-fonte `.prg` (xHarbour/Harbour) do sistema GAN (ERP
> Fast Shop S.A.), banco Oracle. Este documento cobre as regras de negócio de: conferência de
> recebimento de mercadoria por EAN (`DETENT`/`DETENTLIB`/`EPREEAN`), parametrização de cidade/corte de
> entrega (`ECIDENT`), o canal de pedido digital "Terra" (`TERRALIB`/`TERRAINHD`), pré-romaneio/romaneio
> de expedição (`FROMPRE`/`FROMNOM`) e a integração diária com a seguradora de garantia estendida
> Assurant/Zurich. Pressupõe conhecimento das tabelas já documentadas em
> `docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md`, que serve de baseline (Fase 1,
> majoritariamente `[INFERÊNCIA]` para estas tabelas) e é confirmada, corrigida ou complementada abaixo
> onde o corpo das funções foi efetivamente lido.
>
> Convenção: cada regra cita a fonte no formato `arquivo.prg:linha` ou nome de função. Trechos
> deduzidos sem confirmação direta no código continuam marcados **[INFERÊNCIA]**.

## Resultado da triagem de escopo (o que tem e o que não tem relação real com o subtema)

- `cor_terrainhd.prg` — **sim**, núcleo da correção de dados do pedido digital (CPF/RG/telefone) e de
  ajuste do caixa/TEF do site. Lido por inteiro.
- `altera_hcorte_transp.prg` — **sim**, é a única rotina do escopo que manipula `ECIDENT`
  (manutenção em lote do horário de corte). Lido por inteiro.
- `api-expedition.prg` — **parcialmente**. É a API REST do app do vendedor/painel "Kruzer" para
  Pick&Pack (baixa de nota, captura de IMEI/hexa, expedição Ultrafast). Das seis tabelas do escopo,
  **só referencia `FROMNOM`** (criação do cabeçalho de romaneio na baixa Ultrafast,
  `api-expedition.prg:1962-1991`). Não toca `DETENT`, `DETENTLIB`, `EPREEAN`, `ECIDENT`, `TERRALIB`,
  `TERRAINHD` nem `FROMPRE` (confirmado por grep integral do arquivo — 2062 linhas).
- `ss_gan_pedsite_correcao.prg` — **sim**, rotina de correção de pequenas divergências de valor entre
  `TERRALIB`/`FCARPED`/`FCARP_CP` e os pagamentos registrados em `TEFSITE`/`FCPGMULT`, para permitir o
  faturamento automático sem intervenção manual. Lido por inteiro.
- `imp_celular.prg` — **não tem relação com este subtema**. É a importação de arquivos de cadastro de
  planos de celular (operadora, plano, preço) para `FCADCEL`/`FTABCEL`/`FCOMCEL` — catálogo de produto
  de serviço de telecomunicações, não conferência de recebimento, cidade, pedido digital ou romaneio.
  Confirmado por grep integral: nenhuma ocorrência de `DETENT`, `EPREEAN`, `ECIDENT`, `TERRALIB`,
  `TERRAINHD`, `FROMNOM` ou `FROMPRE`. Documentado brevemente ao final por transparência (foi lido por
  inteiro, 801 linhas).
- `verif_assurant_dia.prg` — **sim**, é a rotina diária de apuração/envio de vendas e cancelamentos de
  garantia estendida para as seguradoras. Lido por inteiro (2573 linhas). Não referencia nenhuma das
  seis tabelas do escopo (`DETENT` etc.) — é incluída no escopo da tarefa pelo tema "integração com
  seguradora", não pelas tabelas.
- `rec_pedbol.prg` — **sim**, recuperador de pedidos na condição de pagamento Boleto que foram
  "derrubados" pelo expurgo automático; manipula `TERRALIB` diretamente. Lido por inteiro.
- `excl_ped_tlv.prg` — **sim**, exclusão manual (com senha/autorização) de pedidos de Televendas (TLV);
  manipula `TERRALIB->TTPLIB`. Lido por inteiro.
- `send_status_web.prg` / `send_status_web_pend.prg` — **sim**, são o par de daemons (processos
  contínuos via fila MQ) que enviam o status do pedido GAN de volta para o site/hotsite a partir de
  `TERRALIB`. São **o mesmo programa duplicado**, diferindo apenas no filtro de status que cada um
  processa (ver seção própria). Lidos por inteiro (1819 e 1820 linhas).
- `libintegra.prg` — **sim**, mas é uma biblioteca de ~38.900 linhas com dezenas de funções não
  relacionadas ao escopo (integração WCS, MQ, VTEX, MDM, Apple DEP, SGS, folha de pagamento etc.). Foi
  varrida por `grep -in "detent|epreean|ecident|terralib|terrainhd|fromnom|frompre"` (1139 ocorrências
  de `terralib`/`terrainhd`/`fromnom`/`epreean`; **zero** ocorrências reais de `detent` — os "matches"
  de `detent` são falsos positivos da string `nQtdeTentativas`) e as funções mais relevantes foram lidas
  por inteiro: `GeraPedidoGAN()` (criação do pedido GAN a partir de `TERRAINHD`, trecho de gravação de
  `TERRALIB` em `libintegra.prg:29220-29278`), `MDM_gravar_dados_CadProd()` (gravação de `EPREEAN` a
  partir do MDM, `libintegra.prg:12307-12330`), `RetCodigoTransp()` (uso de `FROMNOM` para resolver a
  transportadora de uma NF, `libintegra.prg:9711-9749`), `ArquivarRegistroTerraInHd()` /
  `TemArquivadoTerraInHD()` (arquivamento/expurgo de `TERRAINHD`, `libintegra.prg:34863-34932`) e
  `GAN_Monta_String_Track_Caixa()` (montagem de mensagem de tracking usando `TERRAINHD`/`TERRALIB`/
  `FROMNOM`, `libintegra.prg:8639-9010`). **Nenhuma ocorrência real de `DETENT`/`DETENTLIB` foi
  encontrada em `libintegra.prg`** — a gravação/leitura dessas tabelas fica em outras rotinas
  (`edinfimp.prg`, `acertaqr.prg`, `gan_467.prg`, `gan_supply.prg`, conforme já apontado no documento de
  dados da Fase 1) que **não fazem parte do escopo de arquivos desta tarefa**.
- `libintegrator.prg` — **sem relação alguma com o subtema**. Grep integral (3472 linhas) por todas as
  seis palavras-chave (`detent`, `epreean`, `ecident`, `terralib`, `terrainhd`, `fromnom`, `frompre`)
  retornou **zero ocorrências**. Não foi lido em detalhe além do grep de varredura.

### Limitação relevante para quem for reimplementar

Nenhum dos arquivos efetivamente lidos nesta tarefa grava ou lê `DETENT`/`DETENTLIB` (conferência de
recebimento por EAN). A seção sobre esse tema abaixo **reproduz a hipótese já registrada na Fase 1**
(`docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md`, tabelas `DETENT`/`DETENTLIB`),
sem confirmação ou correção adicional. Para especificar o fluxo funcional de conferência de
recebimento com precisão de código, é necessário um levantamento dedicado de `edinfimp.prg`,
`acertaqr.prg` e das telas de conferência em `gan_supply.prg`/`gan_467.prg`, que não estavam no escopo
de arquivos desta tarefa. **Sinalizado para validação humana antes de qualquer especificação de reescrita
desta parte.**

---

## Conferência de Recebimento de Mercadoria por EAN (DETENT / DETENTLIB / EPREEAN)

### O que pôde ser confirmado nesta tarefa

`EPREEAN` (tabela de EAN/código de barras confirmado por produto) é alimentada pela integração de
**MDM (Master Data Management)** de cadastro de produto, na função `MDM_gravar_dados_CadProd()`
(`libintegra.prg:11838` em diante, gravação em `libintegra.prg:12281-12330`). O fluxo é:

1. Recebe do MDM (via fila MQ) um lote de dados de cadastro de produto, incluindo `cSKU` (MFAB+MCOD),
   `cEAN`, `cTipoBarra` e `cCodigoBarra` (código de barras auxiliar/caixa).
2. Valida a linha (`ELINHA`), o tipo de produto (`EPRODUT`), a marca (`EFABRIC` — cria se não existir) e
   as categorias de seguro/garantia (`ECATSEG`/`ECATGAR`); qualquer falha gera um código de erro
   numérico textual (ex.: `"0067 - Produto substituto nao cadastrado"`, `"0068 - Linha do Produto nao
   cadastrada"`, `"0069 - Codigo do Tipo de Produto nao cadastrado"`, `"0100 - Codigo da Categoria de
   Seguro nao cadastrada"`, `"0101 - Codigo da Categoria de Garantia nao cadastrada"`,
   `"0102 - Codigo EAN ja existente para outro produto"`) e interrompe a gravação
   (`libintegra.prg:12232-12288`, retorno `.F.`).
3. Grava/atualiza `ECADBAR` (cadastro de código de barras — tabela **fora do escopo desta tarefa**, mas
   irmã direta de `EPREEAN`): `ECADBAR->CODGAN := cSKU`, `ECADBAR->CODBAR := cEAN`
   (`libintegra.prg:12290-12304`).
4. Grava/atualiza `EPREEAN` por `PCOD := cSKU` (`libintegra.prg:12307-12329`):
   ```
   epreean->peanfh   := cEAN     // "EAN de fábrica"
   epreean->pdtfh    := date()
   epreean->puserfh  := "MDM"
   epreean->peanclt  := cEAN     // "EAN de cliente" — MESMO VALOR do peanfh
   epreean->pdtclt   := date()
   epreean->puserclt := "MDM"
   epreean->pdiverg  := 0
   epreean->pvalid   := .t.
   ```

**Correção à hipótese da Fase 1:** o documento de dados especulava que `PEANFH` e `PEANCLT` seriam dois
EANs potencialmente *diferentes* — um "confirmado pela fábrica" e outro "confirmado pelo cliente/equipe
de cadastro", com `PDIVERG` sinalizando divergência entre eles. Na única rotina de gravação efetivamente
lida (`MDM_gravar_dados_CadProd`), **os dois campos recebem sempre o mesmo valor** (`cEAN`, vindo do
MDM), o usuário gravado em ambos é sempre `"MDM"`, e `PDIVERG` é sempre zerado no cadastro via MDM.
Isso é consistente com `EPREEAN` sendo, nesta via de entrada, um **cadastro mestre de EAN por produto**
(uma foto do EAN "correto" segundo o MDM) e não, como a Fase 1 supôs, um registro de confronto entre
dois EANs potencialmente divergentes coletados em momentos distintos do processo de recebimento. É
possível que outras rotinas (`cad_codbar.prg`, `ean_coleta.prg`, `ean_correio.prg` — fora do escopo
desta tarefa) gravem `PEANCLT`/`PDIVERG` de forma divergente do `PEANFH` em outro contexto (ex.:
coleta manual em loja divergente do cadastro de fábrica); isso **não foi confirmado nem descartado**
aqui e precisa de validação humana/leitura adicional daquelas rotinas antes de se assumir qualquer
comportamento diferente do observado. **[INFERÊNCIA PARCIAL — fonte primária apenas para a via MDM]**

Fonte: `libintegra.prg:11838-12330` (função `MDM_gravar_dados_CadProd`).

### O que permanece como hipótese não confirmada nesta tarefa (herdada da Fase 1)

O restante da descrição a seguir **não foi verificado nos arquivos lidos nesta tarefa** — é a hipótese
registrada em `docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md` e é reproduzida aqui
apenas para dar contexto ao leitor deste documento; deve ser tratada como **[INFERÊNCIA]** até uma
leitura dedicada de `edinfimp.prg`/`acertaqr.prg`/`gan_supply.prg`:

- `DETENT` seria o item de nota fiscal de entrada importada via EDI do fornecedor, chaveado por
  `CNPJ+NF+DTEMISSAO+SEQNF` (ordem 1) e por `CNPJ+PEDIDO+EAN` (ordem 2) — a bipagem de EAN em conferência
  de recebimento localizaria o item pedido/EAN nesta segunda ordem.
- `DETENTLIB` teria o mesmo layout e representaria o estágio "liberado"/conferido do mesmo item, com
  campos adicionais de ficha de conferência (`FICHA`), frete e motivo de ajuste (`MOTIVO`) — a
  diferenciação entre "bruto" (`DETENT`) e "liberado" (`DETENTLIB`) seria, portanto, duas tabelas
  paralelas (não um flag de status numa única tabela), com a liberação copiando/gravando o registro em
  `DETENTLIB` após conferência humana.
- O comportamento do sistema quando o EAN bipado não é reconhecido (ex.: não encontrado em
  `EPREEAN`/`ECADBAR`, ou não localizado na ordem 2 de `DETENT`/`DETENTLIB`) **não foi observado em
  nenhum arquivo lido** — nem nesta tarefa nem na Fase 1. Este é um ponto que precisa de validação
  humana/leitura de código adicional antes de qualquer especificação de comportamento de erro para a
  reescrita.

---

## Cidade de Destino e Horário de Corte de Entrega (ECIDENT)

`ECIDENT` parametriza, por **filial de origem (CD expedidor)** e **transportadora**, o horário-limite
para que um pedido ainda seja considerado "dentro do prazo" de despacho para uma determinada cidade de
destino. A chave primária confirmada é `CEMP+CFILORIG` (ordem 1), com uma segunda ordem por `CCIDDEST`
(cidade de destino) usada em consultas de prazo de entrega a partir de outros módulos (ex. `ganlib3.prg`,
fora do escopo desta tarefa).

### Manutenção do horário de corte — `altera_hcorte_transp.prg`

A única rotina do escopo que **altera** `ECIDENT` é `altera_hcorte_transp()`
(`altera_hcorte_transp.prg:6-81`), um utilitário de tela (não uma API) operado manualmente:

1. O operador informa o **CD** (`ccodCD`, validado contra `GANEMP` por `viewseek`/`test_seek`,
   `altera_hcorte_transp.prg:32-35`) e o **novo horário de corte** no formato `"99:99:99"`
   (`choraCorte`, `altera_hcorte_transp.prg:37-39`).
2. O sistema lista, via `sfGetTransportadoras()` (`altera_hcorte_transp.prg:84-105`), todas as
   transportadoras distintas já cadastradas em `ECIDENT` para aquele CD (`CEMP=1` fixo, `CFILORIG=ccodCD`)
   — a lista é montada varrendo `ECIDENT` sequencialmente a partir do primeiro registro do CD e
   deduplicando por `ECIDENT->CTRANSP`, resolvendo o nome via `SCADGER->RNOM`
   (`altera_hcorte_transp.prg:89-101`). Isso confirma que **cada linha de `ECIDENT` é, no mínimo,
   granular por cidade de destino dentro de uma combinação CD+transportadora** (senão não haveria
   múltiplos registros a varrer para deduplicar a lista de transportadoras).
3. O operador escolhe **uma transportadora** da lista (`myachoice`) e confirma a alteração
   (`sn("Deseja alterar o horario de corte da transportadora : " + ccodtranspSelected + "? ")`,
   `altera_hcorte_transp.prg:49`).
4. Confirmado, o sistema **varre todos os registros de `ECIDENT` daquele CD** (`CEMP` e `CFILORIG`
   fixos) e, para **cada linha cuja `CTRANSP` bate com a transportadora selecionada**, trava o registro
   (`rlock()`) e sobrescreve `ECIDENT->CHORACORTE := choraCorte`
   (`altera_hcorte_transp.prg:53-65`). Ou seja: **a alteração é em massa por transportadora dentro do
   CD** — todas as cidades atendidas por aquela transportadora a partir daquele CD passam a ter o mesmo
   horário de corte de uma só vez; não há alteração de horário por cidade individual nesta rotina.
5. Mensagem final: `"Hora de corte atualizada..."` em caso de sucesso, ou
   `"Hora de corte não foi atualizada ^ Cancelado pelo usuario"` se o operador responder "não" à
   confirmação (`altera_hcorte_transp.prg:67-69`).

Não há, nesta rotina, nenhuma lógica de cálculo de impacto na promessa de entrega — ela apenas altera o
parâmetro. O consumo do horário de corte para calcular data prevista de entrega/bloquear pedidos após o
corte ocorre em outras rotinas (`caixa.prg`/`caixa_lib.prg`, já documentado no levantamento do módulo
Vendas/PDV via `ValidaHorarioCorteTransp` em `caixa.prg:13745-13768`, e `ganlib2.prg`/`gan_1.prg`,
fora do escopo de leitura desta tarefa). **[INFERÊNCIA quanto ao uso downstream, não lido aqui]**

Fonte: `altera_hcorte_transp.prg:1-107` (arquivo lido por inteiro).

---

## Pedido Digital "Terra" (TERRALIB / TERRAINHD)

### O que é o sistema "Terra"

Apesar do nome (herdado do antigo portal parceiro de e-commerce "Terra"), `TERRAINHD`/`TERRALIB` são,
na prática, a **camada de staging de pedidos de canais digitais** da Fast Shop: hotsite próprio,
marketplace, VTEX (plataforma de e-commerce atual), WCS e também canais operados por vendedor
(Click&Collect "CC", Telemarketing "TL", venda de Lista de Casamento "LC"). `TERRAINHD` é o
**cabeçalho** do pedido digital (dados do cliente, endereço, pagamento, prazos); `TERRALIB` é o
**detalhe por item** do mesmo pedido e também a tabela de **acompanhamento de status** exposta de volta
ao site. Confirmado pelo comentário de cabeçalho da própria função que materializa o pedido GAN a partir
desses dados: *"a partir do arquivo terrainhd gera pedidos terra no gan"*
(`libintegra.prg:26874`, função `GeraPedidoGAN`).

### Ciclo de vida: de TERRAINHD para o pedido físico GAN

A função `GeraPedidoGAN()` (`libintegra.prg:26871-29940`, ~3070 linhas, não lida em detalhe integral
dada sua extensão, mas com a gravação central de `TERRALIB` lida por inteiro) é o núcleo que:

1. Lê o pedido pendente em `TERRAINHD` (mais os itens relacionados, presumivelmente `TERRAINCP` —
   tabela citada em `libintegra.prg:222-224` e `34894`, mas fora do escopo documental desta tarefa).
2. Cria/atualiza o pedido físico GAN em `FCARPED`/`FCARP_CP` (cabeçalho e itens do pedido de venda
   "clássico" do GAN).
3. **Para cada item do pedido**, cria ou atualiza um registro em `TERRALIB`
   (`libintegra.prg:29220-29267`), copiando diretamente de `TERRAINHD`:

   | Campo `TERRALIB` | Origem | Observação |
   |---|---|---|
   | `TPED` | `TERRAINHD->NPED` | número do pedido GAN |
   | `TPEDTER` | `TERRAINHD->PEDIDO` | número do pedido no site/hotsite |
   | `PRIORIZADO` | `TERRAINHD->PRIORIZADO` | |
   | `TCLI` | `SCADGER->RCOD` | cliente já resolvido por CPF antes desta gravação |
   | `TCPG` | `TERRAINHD->MEIOPG` | meio/condição de pagamento |
   | `TUSER` | `SEN_NOME` | usuário/processo executando |
   | `TCOD` | `cCodigo` | SKU do item |
   | `TQTE` | `nQte` | |
   | `TUNIT` | `ValorComEncargos(nUnitario, nEncargo, dtPedido)` | valor unitário **já com encargos financeiros** aplicados |
   | `TFRETE` | `TERRAINHD->FRETE` | |
   | `TCODSITE`, `TCAPTURACD` | variáveis internas | código do produto no site / indicador de captura pelo CD |
   | `TSISORIG` | `TERRAINHD->SISORIGEM` | sistema de origem (ex. VTEX) |
   | `TPLN_PRIME` | `TERRAINHD->PLANOPRIME` | indicador de plano "Prime" |
   | `TTPLIB` | `If(TERRAINHD->STATUS=="3","C","P")` | **"C"=cancelado, "P"=pendente** (ver vocabulário completo abaixo) |
   | `TDATA` | `CTOD(TERRAINHD->DATA)` | |
   | `TSTATUS` | `iif(TERRAINHD->STATUS="3","03",TERRAINHD->STATUS)` | status é herdado de `TERRAINHD`, exceto cancelamento que é normalizado para `"03"` |
   | `TTAB`, `TSUBTAB`, `TCODTABOR` | `TERRAINHD->TABELA/SUBTAB/CODTABOR` | tabela de venda / modalidade (CC=Click&Collect, TL=Telemarketing) |
   | `TEMBRULHO` | `TERRAINHD->EMBRULHO` | |
   | `TVENDEDOR`, `TGERENTE` | `TERRAINHD->VENDEDOR/GERENTE` | |
   | `TTIPO` | `TERRAINHD->TIPO` | |
   | `TSMILE` | `TERRAINHD->TSMILE` | |
   | `TCODLST` | `TERRAINHD->CODLST` | |
   | `TCODCF` | `TERRAINHD->CODCF` | centro de fulfillment/CD |
   | `TPORC_COMI` | `TERRAINHD->PORC_COMIS` | |
   | `TID_HOTSIT`, `TNOME_HOTS` | `TERRAINHD->ID_HOTSITE/NOME_HOTSI` | |
   | `TRESPRECEB` | `TERRAINHD->RESPRECEB` | |
   | `TPRAZO_BOL` | `TERRAINHD->PRAZO_BOLE` | |
   | `TAXBENEF` | `TERRAINHD->AXBENEF` | |
   | `TEMP`, `TFIL` | empresa/filial do `FCARPED` gerado (ou `TERRAINHD->FIL_ESTOQ` para casos de venda de serviço avulso/POSA) | |

   Isso **confirma com alta confiança** a maior parte dos campos que a Fase 1 havia marcado
   `[INFERÊNCIA]` em `TERRALIB` (praticamente toda a tabela de campos documentada na Fase 1 corresponde
   exatamente a esta gravação). Fonte: `libintegra.prg:29220-29278`.

4. Casos de venda de serviço avulso/POSA/TLV (produto sem SKU físico vinculado a estoque) usam
   `cria_frserv_tmp()` para gerar o serviço em vez de item de mercadoria — fora do escopo detalhado
   desta análise.

### Vocabulário de status de `TERRALIB->TSTATUS` / `TERRALIB->TTPLIB`

Confirmado por `send_status_web.prg`/`send_status_web_pend.prg:51-61` (constantes) e pelo uso real ao
longo do arquivo:

| Código | Constante | Significado |
|---|---|---|
| `'  '` (branco) | `STATUSREG_NOVO` | recém-criado, ainda não processado |
| `'00'` | `STATUSREG_PENDENTE` | pendente de faturamento |
| `'01'` | `STATUSREG_NOTA_EMITIDA` | NF emitida, mas ainda não é NF "VF" (venda física validada) |
| `'02'` | `STATUSREG_SEM_PEDIDO_GAN` | pedido do site sem pedido GAN correspondente |
| `'03'` | `STATUSREG_CANCELADO` | cancelado |
| `'04'` | `STATUSREG_COM_INCONSISTENCIA` | inconsistência no faturamento automático |
| `'05'` | `STATUSREG_NOTA_VF` | nota fiscal do tipo VF (venda física) emitida e válida perante SEFAZ |
| `'06'` | `STATUSREG_NOTA_EMITIDA_ENV` | status "nota emitida" já **enviado** ao site |
| `'07'` | `STATUSREG_RETIRADO` | produto retirado (Click&Collect/loja) |
| `'08'` | `STATUSREG_NOTA_VF_ENV` | status "nota VF" já **enviado** ao site |
| `'09'` | `STATUSREG_FINALIZADO` | ciclo do pedido encerrado (não requer mais reprocessamento) |

`TTPLIB` (valores observados ao longo de todo o levantamento): `"P"` = pendente/pronto (default ao criar
o item), `"C"` = cancelado, `"L"` = liberado/reaberto para reprocessamento (usado em
`rec_pedbol.prg:244` e `excl_ped_tlv.prg:134` quando um pedido cancelado volta a ser processável).

### Envio de status ao site — `send_status_web.prg` / `send_status_web_pend.prg`

Estes dois arquivos são **o mesmo programa**, publicado duas vezes com um único filtro de consulta
diferente (confirmado por `diff` linha a linha: a única diferença funcional está na cláusula `WHERE` da
consulta principal; o restante das diferenças é apenas capitalização de `EndIf`/`endif`, sem efeito):

- `send_status_web.prg:545` — processa pedidos com
  `COALESCE(t.tstatus,'  ') NOT IN ('  ','00','01','05')`, ou seja, **pedidos em estágio avançado**
  (nota emitida/enviada, VF, VF enviada, retirado, cancelado, com inconsistência, finalizado — status
  que precisam de acompanhamento fino de mudança de estado).
- `send_status_web_pend.prg:545` — processa pedidos com
  `COALESCE(t.tstatus,'  ') IN ('  ','00','01','05')`, ou seja, **pedidos ainda "recentes"** (novo,
  pendente, nota emitida ainda não VF, ou já VF mas ainda não avançado) — o daemon "de pendentes".

Ambos os processos são **daemons de longa duração** (`Function Main()`, laço contínuo) que se conectam a
uma fila **IBM MQSeries** (`Connect_MQ_Queue_Manager`, `GANMQ_OPENQUEUE_PUT`,
`send_status_web.prg:170-199`), consultam pedidos VTEX excluídos explicitamente (join com `PEDIDO_VTEX`
para não duplicar o fluxo VTEX nativo, `send_status_web.prg:543-546`), e para cada pedido elegível:

1. Monta um objeto de status `oStatus[1..22]` com 22 campos (`STA_OrderID` ... `STA_DateTimeOrder`,
   `send_status_web.prg:25-46`) contendo número do pedido GAN, número do pedido de origem, status, NF,
   valor, dados de romaneio/transportadora, data de entrega programada etc.
2. Resolve o status real cruzando `TERRALIB` com `FCPED_CP`/`FCPED_AT`/`FRSAID` (nota fiscal de saída) e
   `FTABTRAN` (código de transportadora do site) — por exemplo, uma NF do tipo `VF`/`MF`/`XF` validada
   perante a SEFAZ (`Valida_NF_Saida_SEFAZ`) eleva o status para `STATUSREG_NOTA_VF`
   (`send_status_web.prg:644-668`).
3. Trata especificamente o fluxo **Click&Collect/retira em loja/TLV**: enquanto o produto não foi
   retirado (`FRSAID->SDTEE` vazio), mantém o status como "nota emitida" e marca `TERRALIB->TOBS := '#'`
   para **evitar reenvio duplicado do e-mail ao cliente**; quando a retirada ocorre, avança direto para
   `STATUSREG_FINALIZADO` (`send_status_web.prg:676-707`).
4. Calcula se o pedido está "packeado" (`STA_IsPack`) varrendo os itens em `FCARP_CP` via
   `FCARP_CP->(dPack())`, e se contém item de captura de hexa/IMEI (`_hexa`, via `MAT->MPROD`) para
   marcar `STA_IsBilled := "N"` (não permite faturamento automático) quando há hexa pendente
   (`send_status_web.prg:1005-1066`).
5. Monta a mensagem MQ em formato texto pipe-delimited (`'[STL]' + campo1 + '|' + campo2 + ... `) e
   publica na fila (`send_status_web.prg:1080-1092`), e então **regrava `TERRALIB->TSTATUS`** conforme
   uma máquina de estados explícita (`send_status_web.prg:1096-1122`): nota emitida → `06` (enviado);
   cancelado/inconsistência → `09` (finalizado, mais estorno de crédito via `Retorna_Credito` se for
   pedido de Lista de Casamento cancelado, `send_status_web.prg:1100-1104`); NF VF → `08`; retirado →
   `09`; e por fim, se `TERRALIB->TTPLIB == "C"` mas o status ainda não é `03`, força
   `STATUSREG_CANCELADO`.

### Correção de dados do pedido digital — `cor_terrainhd.prg`

Rotina de manutenção em lote (não é API; roda como job/manual) com duas frentes:

1. **Correção de RG/Telefone de `TERRAINHD`**: varre `TERRAINHD` (via cursor direto ou via `SELECT`
   Oracle conforme migração, `cor_terrainhd.prg:17-227`) procurando registros com
   `DESCINCONS` (descrição de inconsistência) contendo um dos textos de erro de RG reconhecidos pela
   função `ErroRg()` (`cor_terrainhd.prg:382-413`):
   *"Obrigatorio o Preenchimento do RG"*, *"RG preenchido esta muito curto"*,
   *"So pode iniciar o RG com letra ou numero!"*, *"Nao pode ter espaco em branco no RG."*,
   *"Caracter invalido no RG: "*, *"Caracteres nao permitidos no RG: "*, *"Numero do RG nao permitido."*,
   *"Preenchimento Invalido"* — ou o texto exato **"Telefone Residencial Invalido"**.
   - Para erro de RG: localiza o cliente em `SCADGER` pelo CPF (normalizado com máscara CPF/CNPJ,
     `cor_terrainhd.prg:30-37`); se o RG do próprio `TERRAINHD` (só sem espaços) já é válido
     (`valida_rg`), usa-o; senão tenta o RG cadastral de `SCADGER->RINSC`; se nenhum dos dois é válido,
     **grava um RG sentinela fixo `"1111111111111X"`** (`cor_terrainhd.prg:44-70`). Se o CPF nem existe
     em `SCADGER`, aplica direto o RG sentinela.
   - Para erro de telefone: mesma lógica, com fallback para o telefone sentinela fixo
     `"(00) 1212-1212"` quando nem o telefone do pedido nem o de `SCADGER` são válidos
     (`cor_terrainhd.prg:57-108`).
   - Em ambos os casos, ao final, **zera as flags de inconsistência**: `TERRAINHD->INCONS := .F.` e
     `TERRAINHD->DESCINCONS := " "` — ou seja, a correção **não resolve o dado de verdade**, apenas
     substitui por um valor sentinela reconhecível para destravar o processamento (faturamento) do
     pedido. **Ponto de atenção para reescrita**: RG "1111111111111X" e telefone "(00) 1212-1212" são
     placeholders artificiais persistidos no cadastro do pedido — se propagados para NF-e ou CRM, podem
     poluir dados de cliente. **[Necessita validação humana sobre impacto downstream.]**
2. **Correção de aprovações de Lista de Casamento** (`wslc_requisicao`/`wslc_lista`, tabelas fora do
   escopo de dados desta tarefa): mesma lógica de RG/telefone sentinela, aplicada aos dados do noivo e
   da noiva de listas pendentes de processamento (`cor_terrainhd.prg:233-321`).
3. **Correção de TEF (Transferência Eletrônica de Fundos) do caixa do site**: concilia registros de
   `TLOJTEF` sem caixa/usuário/data de caixa preenchidos (`TCX=0`) contra `TPAFPGTO`/`TPAFREC` pelo NSU,
   valor e data do documento, e preenche `TCX`/`TUSER`/`TDTCX` quando encontra correspondência única
   (`cor_terrainhd.prg:323-376`). Mensagem de log: `"Ajuste do Caixa do NSU: <nsu> valor: <valor> Data:
   <data>"`.

### Recuperação de pedidos na condição Boleto — `rec_pedbol.prg`

Ferramenta de tela para recuperar um pedido pago em condição **"BO" (Boleto)** que foi
**expurgado/derrubado automaticamente** do carrinho ativo (`FCARPED`/`FCARP_CP`) por decurso de prazo,
mas cujo backup diário (`/home4/bkp/pedidos/fcarped<data>.dbf` / `fcarp_cp<data>.dbf`) ainda existe.

Regras relevantes:

- Se o pedido pesquisado **já é "antecipado"** (existe em `TLOJFAT`, isto é, já tinha uma tela de
  faturamento antecipado gerada), a rotina se recusa a tratar e orienta o uso de outra rotina
  (`"rec_ped2"`): mensagem *"Este pedido e'antecipado. Use 'rec_ped2' !"* (`rec_pedbol.prg:156-159`).
- Se a condição de pagamento não é `"BO"`, mesma recusa com outra mensagem: *"Pedido em cond. diferente
  de BO. Use 'rec_ped2' !"* (`rec_pedbol.prg:169-171`).
- Se o cabeçalho do pedido **ainda existe** em `FCARPED` e a data do pedido é a data de hoje, a
  recuperação é trivial: apenas reativa (`CEMIT := .F.`) e zera as flags de reserva/separação/romaneio
  do item (`DQTE_RES`, `DQTE_AT`, `DPLACA`, `DPACK`, `DEMIT`, `DRUA`, `DBOX`, `DROMANEIO`,
  `DUSERPACK`) — mensagem *"Pedido recuperado com sucesso (DATA DE HOJE) !"* (`rec_pedbol.prg:174-233`).
- Em seguida, **sempre** que o pedido não tem NF associada em `TERRALIB` (`TNF=0`) e está com
  `TTPLIB=="C"` (cancelado), a recuperação **reabre o item na fila de tracking do site**:
  `TERRALIB->TTPLIB := "L"` (liberado) e `TERRALIB->TSTATUS := LogPedSiteStatus(TPEDTER, "00")`
  (volta para `STATUSREG_PENDENTE`), a menos que o pedido seja de origem VTEX
  (`isPedidoSiteVTEX`), caso em que o status não é tocado (`rec_pedbol.prg:235-280`).
- Quando não há cabeçalho/backup do mesmo dia, a rotina **varre até 30 dias de backup diário** anterior
  procurando o par de arquivos `.dbf`/`.cdx` de `fcarped`/`fcarp_cp` daquela data
  (`rec_pedbol.prg:282-352`). Antes de restaurar, calcula `LifeTimePedido(condição, tabela, cliente)` e,
  se `(Date() - data_do_pedido) > nLifeTime`, exibe aviso explícito: *"Este pedido nao deve ser
  recuperado pois ja passou do prazo de N dias.^ Instrua o usuario a gerar um novo pedido e vincula-lo
  no programa de retorno de boleto."* — mas **permite prosseguir mesmo assim** se o operador confirmar
  (`rec_pedbol.prg:378-386`).
- A recuperação permite ao operador **escolher item a item** (e a quantidade a recuperar, até o limite
  vendido originalmente) via tela de múltipla escolha, recalculando o valor total selecionado em tempo
  real (`rec_pedbol.prg:420-497`).
- Antes de gravar em definitivo, verifica se cada item já não foi atendido (`FCPED_CP`, mensagem
  *"Item ja foi atendido: <produto>."*) ou já existe no carrinho ativo (`FCARP_CP`, mensagem
  *"Item ja existente: <produto>."*), pulando esses itens (`rec_pedbol.prg:508-557`).
- Se **nenhum item pôde ser recuperado**, ainda oferece recuperar somente o cabeçalho:
  *"Pedido SEM ITENS, recupera ao menos o cabecalho [s/n] ?"* (`rec_pedbol.prg:578-587`).
- Alerta final fixo para pedidos com celular: *"CASO SEJA UM PEDIDO DE CELULARES, AVISAR AO VENDEDOR, QUE
  ELE DEVE REPASSAR O PEDIDO, PARA REVER OS DADOS DA VENDA DO CELULAR. OU ELE PODERÁ FICAR SEM RECEBER A
  COMISSÃO."* (`rec_pedbol.prg:641-648`), exibido sempre que um cabeçalho é recuperado.

### Exclusão manual de pedidos de Televendas — `excl_ped_tlv.prg`

Ferramenta de tela protegida por **login/senha** (`GANSENHA`) e por autorização adicional por
regra/régua (`_GREGIONAL`, `_desenv`, ou tabela de autorização `montager(1)`), usada para excluir
definitivamente um pedido de Televendas (TLV) do carrinho ativo:

1. Exige usuário e senha do GAN válidos e um dos seguintes: usuário mestre (`GANSENHA->SNIVEL=="0"`),
   usuário na régua regional, usuário na régua `_desenv`, ou autorização explícita via `montager(1)`
   (`excl_ped_tlv.prg:37-51`); recusa com *"Usuario nao permitido"* caso nenhuma condição seja satisfeita.
2. Exige que a tabela de venda informada esteja na régua `_TABTLV` (lista de tabelas de Televendas
   elegíveis, `excl_ped_tlv.prg:59`) e que o pedido exista em `FCARPED`
   (mensagem *"Pedido não encontrado!"* caso contrário).
3. Exige um **motivo textual com no mínimo 10 caracteres** (`excl_ped_tlv.prg:85`).
4. Antes de apagar, chama `VerificaPedido71()` (`excl_ped_tlv.prg:205-237`), que só autoriza a exclusão
   se o pedido **não está emitido** (`!FCARPED->CEMIT`) ou não tem faturamento em `TLOJFAT`, **e** se o
   pedido é de retirada (`"RETIRA" $ CRETIRA`) **e** foi feito por vendedor de loja na tabela `71`
   (mesma filial). Isso é especificamente o cenário de **"pedido de loja" (tabela 71) sobreposto a um
   pedido de televendas do mesmo cliente na mesma data** — a rotina existe para desfazer essa
   duplicidade.
5. Ao apagar (`apagaPedido()`, `excl_ped_tlv.prg:107-200`): se o pedido tinha grupo/cota associado em
   `TERRALIB` (chave `CGRUP+CCOTA`), marca `TERRALIB->TTPLIB := "C"` (cancelado),
   `TERRALIB->TDTLIB := DATE()`, `TERRALIB->TUSER := "SISTEMA"` — isto é, **a exclusão do pedido físico
   sempre reflete cancelamento no acompanhamento digital**, quando aplicável. Em seguida executa
   `Despackped` (desfaz separação física) e apaga fisicamente `FCARPED`/`FCARP_CP`.
6. Todo o evento é registrado em log próprio: `LogaPhoneStore()` grava em `LOGPHSTORE` (empresa, filial,
   pedido, tabela, data do pedido, data/hora da exclusão, usuário, comentário/motivo) — auditoria
   dedicada para esta operação destrutiva.
7. Mensagem de sucesso: *"Pedido excluído com sucesso!"*.

### Correção de divergências de faturamento — `ss_gan_pedsite_correcao.prg`

Rotina batch que roda sobre pedidos de site dos últimos 15 dias e corrige pequenas diferenças
(centavos) entre o valor total do pedido calculado no GAN e o valor efetivamente pago no site
(`TEFSITE`), para permitir que o **faturamento automático** prossiga sem intervenção manual. Fluxo:

1. Chama primeiro `TefSiteStatusIncorreto()` e `GestaoPedidosAjuste()` (correções auxiliares de status
   de `TEFSITE` e de tabela/linha de produto em `TERRAINHD`/`TERRAINCP` quando a inconsistência é do
   tipo *"Produto sem cadas..."* mas sem caracteres não-numéricos residuais — indício de erro de
   formatação, não de produto realmente ausente, `ss_gan_pedsite_correcao.prg:220-241`). Também limpa o
   campo `GIFTCARD` de `TEFSITE` para meio de pagamento `'5208'` quando a régua `_LIMPA_GIFT_LJ` está
   ativa.
2. Para cada pedido do período com `TERRALIB->TTPLIB == "P"` (pendente) e `TEFSITE->STATUS == "P"`:
   soma todos os pagamentos (`TEFSITE->VLRTOTAL`) associados ao `PEDSITE` (`TPEDTER`).
3. Se há **mais de uma forma de pagamento** ou a tabela é `"LC"` (Lista de Casamento), iguala
   `FCPGMULT->PVR1`/`PVR2` (valores de cada parcela/forma de pagamento) ao valor real pago no
   `TEFSITE`, e ajusta `TERRALIB->TFRETE` de acordo (`ss_gan_pedsite_correcao.prg:70-98`).
4. Calcula a diferença (`nDif = valor_do_pedido_calculado - valor_pago`) somando o valor dos serviços
   vinculados em `FRSERV_TMP` (**excluindo especificamente** o ajuste de 1 centavo de tipo de serviço
   `"BY"`, comentário: *"nao ajustar BY com 0.1 centavo"*, `ss_gan_pedsite_correcao.prg:118-136`).
5. Só corrige automaticamente se a régua `_PEDSITE_CORRECAO_01` contém `"TRUE"` **e** a diferença
   absoluta está entre 0 e o limite de **1 real** (`nLimite := 1`,
   `ss_gan_pedsite_correcao.prg:16,137-139`).
6. Tenta primeiro corrigir **pelo valor de um item de quantidade 1** cujo valor unitário seja maior que
   a diferença (`FCARPED->CVRTOT` e `FCARP_CP->DUNIT` são decrementados pela diferença,
   `ss_gan_pedsite_correcao.prg:143-173`); se não encontrar item elegível, tenta corrigir **pelo valor do
   frete** (`FCARPED->CVRFRET`/`FCARP_CP->DVRFRETE`, `ss_gan_pedsite_correcao.prg:175-201`).
7. Caso especial anterior a essa lógica: se há exatamente um item com quantidade > 1 e a diferença entre
   `FCARPED->CVRTOT` e `(FCARP_CP->DUNIT * FCARP_CP->DQTE)` é **exatamente 0.01**, corrige direto sem
   passar pela lógica de item/frete, deslocando 1 centavo do total para o frete
   (`ss_gan_pedsite_correcao.prg:103-114`).

Mensagens de log recorrentes: `"Reparando pedido <TPEDTER>"`, `"Pedido Alterado <TPEDTER> - FCPGMULT
igualado"`, `"Pedido Alterado <TPEDTER> Valor da Diferença: <valor>"`.

### Arquivamento e expurgo de `TERRAINHD` — `ArquivarRegistroTerraInHd()` (libintegra.prg)

Função utilitária (`libintegra.prg:34863-34911`) com duas modalidades:

- **Por `nRecno`** (arquivamento pontual de um registro): marca `TERRAINHD->STATUS := '8'`, copia o
  registro inteiro para a tabela histórica `TERRAINHD_ARQ` (`INSERT INTO terrainhd_arq SELECT * FROM
  terrainhd WHERE sr_recno = ?`) e **remove** o registro de `TERRAINHD`.
- **Sem `nRecno`** (rotina de manutenção geral, presumivelmente agendada): duas políticas de expurgo
  distintas e **sem arquivamento** para os cancelados:
  1. Pedidos com `STATUS='3'` (cancelado) e mais de **5 dias** desde a data do pedido são
     **apagados diretamente** de `TERRAINHD` **e** de `TERRAINCP`, sem passar por `TERRAINHD_ARQ`
     (`libintegra.prg:34886-34896`).
  2. Pedidos com mais de **30 dias** desde a data do pedido (qualquer status) recebem
     `STATUS := '9'` e são **apagados** de `TERRAINHD` (também sem passar por `TERRAINHD_ARQ` nesta
     branch — o `UPDATE`/`DELETE` aqui não copia para a tabela de arquivo, diferente do caminho "por
     `nRecno`") (`libintegra.prg:34898-34908`).

  **Ponto de atenção para reescrita**: a rotina "sem `nRecno`" marca status `'9'` e depois deleta sem
  arquivar — ou seja, **registros expurgados pela política automática de 30 dias não ficam disponíveis
  em `TERRAINHD_ARQ`** (só ficam lá os arquivados explicitamente "por `nRecno`"). Isso é consistente
  com o comportamento de `TemArquivadoTerraInHD()` (`libintegra.prg:34921-34931`), que apenas checa
  existência em `TERRAINHD_ARQ` por `PEDIDO` para decidir se um pedido site deve ser considerado
  "já processado historicamente" ou se deve ser reprocessado — **pedidos expurgados aos 30 dias sem
  arquivamento explícito por `nRecno` "somem" completamente do sistema**, o que pode causar
  reprocessamento indevido caso o pedido reapareça (ex.: reenvio duplicado do site) depois do expurgo.
  **[Necessita validação humana — comportamento pode ser intencional (dado antigo demais para
  importar) ou um efeito colateral não avaliado.]**

Fonte: `libintegra.prg:34863-34932`.

---

## Pré-Romaneio / Romaneio (FROMPRE / FROMNOM)

### O que foi confirmado nesta tarefa

Nenhum dos arquivos deste escopo grava ou lê `FROMPRE` (pré-romaneio/agendamento de doca WMS). A única
tabela de romaneio tocada pelos arquivos lidos é `FROMNOM` (romaneio "final"), em dois pontos:

1. **`api-expedition.prg` — criação do romaneio na baixa Ultrafast** (procedure `BaixaUltrafast()`,
   `api-expedition.prg:1962-1991`, chamada a partir de `postDispatchOrder`/fluxo de expedição do painel
   Kruzer). O número do romaneio (`nRomaneio`) é obtido **antes** desta procedure, na function
   `postRomaneio()` (`api-expedition.prg:1829-1951`), via `PegaID("ROMANEIO", cFilial, "", nEmpresa)`
   — ou seja, **o romaneio é um número sequencial obtido por filial/empresa através do gerador de IDs
   padrão do sistema (`PegaID`), não uma tabela de reserva/agendamento prévio como seria `FROMPRE`**.
   Ao expedir, `FROMNOM` é gravado diretamente (sem passar por `FROMPRE`):
   ```
   fromnom->(DbAppend())
   fromnom->nemp    := nfir
   fromnom->nfil    := ffir  (ou filial do operador logístico, se pedido "X4")
   fromnom->nrom    := nRomaneio
   fromnom->ntransp := cCodTransp
   fromnom->nmot    := nNomeMotorista
   fromnom->nplaca  := cPlaca
   fromnom->nuser   := "PICK"
   fromnom->ndt     := DATE()
   fromnom->ncpf    := TRANSFORM(cCPFMotorista, "@r999.999.999-99")
   ```
   Note que campos como `NRG`, `NCONF1/2/3`, `NAJUDANTE1/2/3` (documentados como existentes na Fase 1)
   **ficam explicitamente comentados/não preenchidos** neste fluxo (`api-expedition.prg:1979-1985`) —
   confirma que são campos legados de romaneio "manual" (conferentes/ajudantes de carga física) não
   aplicáveis ao fluxo de expedição via app.
   Em seguida, na mesma procedure: dá baixa dos itens pendentes de expedição em `EPEND`, e grava na NF
   de saída (`FRSAID->SDTSAI`, `FRSAID->STRANS`, `FRSAID->SROMANEIO`, `FRSAID->SHRDOC`) e no item do
   pedido (`FCPED_CP->DDTSAI`, `DDTENTR`, `DTRANSP`, `DROMANEIO`, `DPLACA`) os mesmos dados de romaneio e
   transportadora (`api-expedition.prg:2029-2059`).

2. **`libintegra.prg` — resolução da transportadora de uma NF via romaneio** (função
   `RetCodigoTransp(cTipo="N", ...)`, `libintegra.prg:9711-9749`, usada para montar mensagens de
   tracking): se a NF de saída (`FRSAID`) tem `SROMANEIO` preenchido, o código da transportadora é obtido
   de `FROMNOM->NTRANSP` posicionando por `NEMP+NFIL+NROM = SEMP+SFIL+SROMANEIO`. Há uma exceção
   hardcoded: para a filial `"63"` com romaneio `999999`, a transportadora é fixada como `"FAST SH"`
   (frota própria/interna), sem consultar `FROMNOM` (`api-expedition.prg` não; `libintegra.prg:9728-9729`).
   Se não há romaneio, o código de transportadora vem de `FCPED_CP->DTRANSP` diretamente (fluxo sem
   romaneio formal).

### O que permanece como hipótese herdada da Fase 1 (não confirmado nesta tarefa)

`FROMPRE` (pré-romaneio, chaves `REMP+RFIL+RROM` e `REMP+RFIL+RNF+RSERIE`) seria a etapa de
**agendamento de doca** (campos `RDOCA`, `RHORAINI`, `RHORAFIM`) que antecede `FROMNOM`, usada
principalmente em `cor_preromwms.prg` e trechos de `ganlib2.prg` (linhas ~78985-82426, conforme a Fase
1) — **nenhum desses arquivos fez parte do escopo desta tarefa**. A relação `FROMPRE → FROMNOM` (mesma
tripla `EMP+FIL+ROM`) documentada na Fase 1 é plausível mas não foi confirmada por leitura de código
aqui; o fluxo Ultrafast lido nesta tarefa **grava `FROMNOM` diretamente, sem qualquer referência a
`FROMPRE`**, o que sugere que **nem todo romaneio passa por um pré-romaneio WMS** — pode haver dois
fluxos de geração de romaneio paralelos (um ligado ao WMS via `FROMPRE`, outro direto via app/API para
operações Pick&Pack/Ultrafast). **[Necessita validação humana — hipótese não confirmada.]**

---

## Integração com Seguradora Assurant/Zurich (verif_assurant_dia.prg)

### Achado importante: a rotina atende DUAS seguradoras, não só a Assurant

Apesar do nome do arquivo e do enunciado da tarefa ("integração com seguradora Assurant"), o código
(`Function main(cTipoProc, cSeguradora, cReproc)`, `verif_assurant_dia.prg:29`) processa **duas
seguradoras de garantia estendida** através do mesmo laço, diferenciadas pelo parâmetro `nSeg`:
`nSeg==1` = **Assurant**, `nSeg==2` = **Zurich** (comentário explícito: *"PR27731, PR27904 ...
Realizar sempre as chamadas para Zurich primeiro"*, `verif_assurant_dia.prg:1-14`, e
`For nSeg := nTotalSeg To nNumSeg Step -1`, `verif_assurant_dia.prg:199`, que por padrão roda `nSeg=2`
depois `nSeg=1`, i.e., Zurich antes de Assurant, conforme a regra 2 do comentário de cabeçalho). A
seleção de seguradora por certificado é feita por **prefixo do número do certificado**: certificados
que começam com `"11"` são Zurich; os demais são Assurant (`verif_assurant_dia.prg:282-284` e
repetido em várias validações) — comentário explícito: *"Com a implantacao da Zurich os certificados
iniciam-se com '11'"*. Há também uma data de corte por seguradora: `_data_new_gar` (início da vigência
Assurant) e `_DT_SEG_ZURICH` (início da vigência Zurich), usadas pela função `SeguradoraZurich(data)`
(fora do escopo de leitura desta tarefa, mas referenciada extensivamente) para decidir qual seguradora
era vigente na data da venda da garantia.

### O que é verificado diariamente

A rotina roda em modo **Automático** (`cTipoProc="A"`, processa o dia anterior até a data de referência
menos `_NUM_DIAS_GAR` dias de retrocesso, `verif_assurant_dia.prg:126-129`) ou **Manual**
(`cTipoProc="M"`, operador informa a data, `verif_assurant_dia.prg:89-119`), com três etapas por
seguradora:

**Etapa 1 — Vendas do dia** (`verif_assurant_dia.prg:229-830`): varre `FRSERV` (registros de serviço
tipo garantia estendida, `GSERV="G"`) com `GDTVENGAR` (data de venda da garantia) no período, e **exclui**
o certificado do envio — registrando o motivo em `aDadosLog` — em qualquer uma destas condições, na
ordem avaliada:

| Motivo (texto literal do log) | Condição |
|---|---|
| `"VENDA ASSURANT/ZURICH"` | data da venda pertence à seguradora "errada" para este laço (`nSeg`) |
| `"VENDA ASSURANT/ZURICH POR CERTIFICADO"` | prefixo do certificado não bate com a seguradora do laço |
| `"CERTIFICADO EM BRANCO"` | `FRSERV->GCERT` vazio |
| `"ANULADO E NAO LANCADO NO CAIXA"` | `GSTATUS="A"` (anulado) e não lançado no caixa |
| `"VALOR DO SERVICO MENOR QUE ZERO"` | `GVRSERV <= 0` |
| `"NAO LANCADO NO CAIXA"` | `!GLANCCX` e não é reprocessamento forçado |
| `"CAIXA ABERTO PARA DATA DE COMPRA"` | o caixa (`TLOJSDO`) da data de compra ainda está aberto (`!LFECH`) |
| *(sem log, apenas `Loop`)* | já enviado (`GENVSTATUS="S"`) e não é forçado nem reprocessamento |
| `"DATA DE CANCELAMENTO SUPERIOR A DATA DE PROCESSAMENTO"` | `GSTATUS="C"` e `GDTCANCCX > dtProc` |
| `"BOLETO NAO FATURADO"` | condição de pagamento `"BO"` e (Assurant: bilhete ainda não gerado / Zurich: `EhRecProvisorio`) |
| `"NOTA FISCAL DEVOLVIDA"` | `!Servico_NaoEnvia_Seguradora()` — produto com nota fiscal devolvida, pendente de transferência |
| `"VENDA JA ENVIADA ANTERIORMENTE"` | certificado já consta no log de envios (`CertifJaEnviado`) |
| `"NOTA FISCAL SEM REMESSA"` | não foi localizada a NF de expedição do produto vinculado à garantia |

Se o registro passa por todas as validações, grava a linha de venda na tabela temporária via `grava()`
(ver abaixo) e sinaliza `GENVSTATUS := "S"`, `GDTTFAT`/`GDTTPG := dtProc`.

**Etapa 2 — Cancelamentos do dia** (`verif_assurant_dia.prg:833-997`): varre `FRSERV` por
`GDTCANCCX` (data de cancelamento) no período. Condição de elegibilidade: (`GSTATUS="C"` com
`GDTCANCCX <= wdtfin` e, para Assurant, `GDTVENGAR <= wdtinicio`) OU (`GSTATUS="A"` e `GLANCCX`), **e**
a data de venda pertence à seguradora certa. Mesma checagem de prefixo de certificado. Para Zurich,
checa adicionalmente se o cancelamento já consta como **enviado com erro** em
`FRSERV_INTEGRA_LOG` (`TIPO='C'`, `STATUS='E'`) para não duplicar. Grava com `grava(cancmesseguinte,
...)` (constante `"3"` — mesmo código usado tanto para "cancelado mês seguinte" quanto "cancelado mês
mesmo mês", ambos definidos como `"3"` em `verif_assurant_dia.prg:23-24`, ou seja, **sem distinção real
de código entre os dois casos no código atual** — provável simplificação/código morto de uma
distinção antiga).

**Etapa 3 — Transferências** (`verif_assurant_dia.prg:998-1002`): **bloco vazio** — o `ElseIf i==3`
existe na estrutura do laço (`For i = 1 to 3`) mas **não contém nenhuma instrução**. É um placeholder
não implementado. **[Achado relevante: qualquer especificação de reescrita que assuma tratamento de
"transferência de garantia" nesta rotina deve ser revista — o código atual não faz nada nesta etapa.]**

**Reenvio manual de certificados**: após as 3 etapas, a rotina também processa a tabela `REENV_SEG`
(`REENVIAR='S'`), permitindo reenviar certificados específicos manualmente
(`verif_assurant_dia.prg:1012-1024`), decidindo entre venda/cancelamento pelo `GSTATUS` do serviço.

### Geração do arquivo para a seguradora

Após consolidar os registros elegíveis numa tabela temporária (`FRSERVTMP`, estrutura espelhada de
`FRSERVTR`), a rotina gera um **arquivo de texto de largura fixa** (layout posicional, 1300+ caracteres
por linha) com cabeçalho (`"00"+...`), um registro por certificado (tipo `"VN"`=venda ou `"CA"`=
cancelamento) e rodapé (`"99E"+...`) (`verif_assurant_dia.prg:1026-1199`). Nomenclatura do arquivo:
Assurant = `"vendgar_" + ddaamm`; Zurich = `"ge" + ddaamm`. Em produção, o arquivo é copiado por `cp`
para pastas específicas de SFTP de cada seguradora (`/home2/garantia/assurant/out/`,
`/home2/garantia/zurich/env/`) e uma cópia de auditoria fica em pastas internas (`.../fast/out/old/`).
Fora de produção, o arquivo é enviado por e-mail interno em vez de copiado para a pasta de SFTP
(`verif_assurant_dia.prg:1217-1250`). Em seguida chama `Gera_Vendgar2()` para também gerar uma cópia em
CSV/planilha para consumo da área de serviços (não detalhado aqui).

### Regras de negócio auxiliares confirmadas

- `Verifica()` (`verif_assurant_dia.prg:2112-2181`): antes de processar a venda, recalcula o **custo de
  reposição** do serviço quando `GREP <= 1` (valor sentinela de "custo não calculado") via
  `RetCustoReposicao`, e localiza o título a receber (`TCREC`, `RDOCTIP="SX"`) vinculado ao certificado —
  necessário para os cálculos financeiros de repasse.
- `IdValorProd()` (`verif_assurant_dia.prg:2468-2555`): identifica o valor do **produto segurado** (não
  o valor do serviço de garantia), priorizando o valor com encargos financeiros do item de venda
  (`FRSCOMP`, via `ValorSemEncargos`/inversamente `ValorComEncargos`) sobre o valor bruto gravado no
  próprio registro de serviço (`FRSERV->GVRPROD`).
- `CertifJaEnviado()` (`verif_assurant_dia.prg:2558-2573`): consulta `LOG_SERVICOS_ENVIOS` por
  `MOTIVO LIKE 'GERADO REGISTRO NO ARQUIVO%'` — é o mecanismo de idempotência que impede reenvio
  duplicado de uma **venda** (não se aplica a cancelamento, conforme comentário explícito na própria
  função: *"Deve ser utilizado somente para a verificacao no momento da geracao da VENDA, nao para o
  CANCELAMENTO"*).
- O cálculo de repasse financeiro (IOF, prêmio líquido, PIS, COFINS, comissão de agenciamento, IRRF)
  embutido na montagem da linha do arquivo (`verif_assurant_dia.prg:1076-1118`) satura qualquer
  resultado menor que `-0.99` para `0` (proteção contra arredondamento negativo) — regra de negócio
  financeira que precisa ser replicada com atenção em uma reescrita (é uma tolerância de correção de
  ponto flutuante, não uma regra de negócio "pura").

---

## Nota sobre `imp_celular.prg` (fora do escopo real deste subtema)

Conforme identificado na triagem, `imp_celular.prg` não possui nenhuma relação com conferência de
recebimento, cidade/corte, pedido digital "Terra" ou pré-romaneio/romaneio. Documentado aqui apenas por
transparência (arquivo lido por inteiro conforme exigido pelo escopo de arquivos da tarefa):

- É um menu de **duas rotinas de importação de arquivo texto** (`;`-delimitado) para o catálogo de
  planos de celular vendidos em loja: `Imp_Planos()` (cadastro de plano por operadora, grava `FCADCEL`)
  e `Imp_PrecoCelPlanos()` (preço de celular × plano por tabela de venda, grava `FTABCEL`).
- Regra de negócio notável: ao desativar um plano (`PLANO_ATIVO="N"`), a rotina `DesativarPlano()`
  (`imp_celular.prg:353-425`) desativa em cascata a precificação (`FTABCEL->CATIVO`) e a comissão de
  habilitação (`FCOMCEL`) daquele plano; se não sobrar nenhuma precificação ativa para o plano, o
  registro do próprio plano em `FCADCEL` é **excluído fisicamente** (não apenas marcado inativo).
- Cada arquivo processado é renomeado por estágio: `.txt` → `.proc` (em processamento) → `.ok`
  (sucesso), `.err` (falha de validação) ou de volta a `.txt` (usuário cancelou a confirmação) — padrão
  de controle de fila por extensão de arquivo, sem uso de tabela de controle de lote.

---

## Resumo dos pontos que precisam de validação humana antes de virar código

1. **`DETENT`/`DETENTLIB`** — nenhum arquivo lido nesta tarefa toca essas tabelas; a especificação de
   conferência de recebimento por EAN aqui é herdada sem confirmação da Fase 1 e precisa de leitura
   dedicada de `edinfimp.prg`/`acertaqr.prg`/`gan_supply.prg`/`gan_467.prg` antes de virar código.
2. **`EPREEAN->PEANFH` vs `PEANCLT`** — confirmado que a via de entrada MDM grava os dois campos com o
   mesmo valor (não há divergência possível por esse caminho); permanece incerto se outra via de
   entrada (coleta manual/loja) grava valores efetivamente diferentes, ativando `PDIVERG`.
3. **`FROMPRE`** — não confirmado nesta tarefa; o fluxo Ultrafast lido grava `FROMNOM` diretamente sem
   depender de `FROMPRE`, sugerindo que podem existir dois fluxos de geração de romaneio (um via WMS/
   `FROMPRE`, outro via app/API). Precisa de leitura de `cor_preromwms.prg` para confirmar.
4. **Expurgo de `TERRAINHD` sem arquivamento** — a política automática de 30 dias (`STATUS='9'`) deleta
   sem copiar para `TERRAINHD_ARQ`, ao contrário do caminho de arquivamento explícito por `nRecno`.
   Confirmar se isso é intencional antes de replicar o comportamento em Java (perda de histórico).
5. **RG/telefone sentinela em `cor_terrainhd.prg`** (`"1111111111111X"` / `"(00) 1212-1212"`) — dados
   fictícios persistidos no cadastro do pedido para destravar processamento; validar se algum sistema
   downstream (NF-e, CRM, seguradora) consome esses campos assumindo dado real.
6. **Etapa 3 (Transferências) de `verif_assurant_dia.prg`** — código vazio/placeholder; qualquer
   requisito de negócio sobre "transferência de garantia entre seguradoras/produtos" não está
   implementado na rotina atual e precisa ser levantado separadamente (não há o que reconstituir do
   código, pois não existe).
7. **Constante `cancmesmomes`/`cancmesseguinte`** ambas valendo `"3"` em `verif_assurant_dia.prg:23-24`
   — parecem ser vestígio de uma distinção de negócio (cancelamento no mesmo mês da venda vs. no mês
   seguinte) que não existe mais no código atual; confirmar com a área de negócio se essa distinção
   ainda é necessária na reescrita.
