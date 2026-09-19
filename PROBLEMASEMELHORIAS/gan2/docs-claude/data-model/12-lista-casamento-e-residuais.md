# Modelo de Dados — Lista de Casamento e Tabelas Residuais

> Domínio: `LSTCASAM`, `LSTCOBS`, `LSTSTATUS`, `FRSERV`, `EFHPROD`, `ECADBAR`, `VVTMP2`
> Reconstruído a partir do uso no código-fonte xHarbour/Harbour (`ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, comentários), sem acesso a DDL Oracle centralizado.
> Fonte primária consultada: `docs-claude/appendix/_consolidado_analises_legadas.md` (seções FRSERV/FNFSERV/EFHPROD/ECADBAR — análises de NFSe já validadas em produção). Onde o consolidado já continha a resposta, ela foi usada como base e complementada com grep exaustivo no código-fonte.

---

## LSTCASAM
**Propósito de negócio:** Tabela de **itens** da Lista de Casamento (um registro por produto escolhido pelo casal). É o coração operacional do módulo: controla o ciclo de vida de cada presente — da inclusão na lista, passando pela compra (nota fiscal de venda), pela autorização de entrega (AF), pela remessa/transferência entre filiais (notas "R4"/"R5"), até a eventual devolução (notas "D4"/"D5"/"DF"). Cada linha representa "1 produto dentro de 1 lista de um casal".
**Prefixo de campos:** `N` (ex.: `NCOD`, `NPED`, `NNF`)
**Chave de consulta / índice principal:** ver seção Índices abaixo — não há uma "chave primária" única evidente; o sistema usa `SR_RECNO` (campo sintético tipo ROWID/sequencial da tabela Oracle, usado como se fosse `RECNO()` do DBF legado) como identificador de linha físico, e `NCODLST+NCOD+NSEQ` como chave lógica do item dentro da lista.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| SR_RECNO | NUMBER (pseudo-coluna, tipo ROWID/sequência) | Não | Identificador físico do registro, usado no lugar do `RECNO()` do DBF (migração para Oracle). Usado em `DELETE FROM LSTCASAM WHERE SR_RECNO=?` e em updates pontuais | grep `lstcasam->sr_recno`, `lcasam.prg:1323,8918,8982,8988` |
| NCODLST | NUMBER(6) | Não | Código da Lista de Casamento (FK lógica para `LSTCOBS->BCODLST`). Preenchido a partir de `nCodLst`/`PegaID` na criação | `lcasam.prg:4328` |
| NSEQGERAL | NUMBER | Sim | Sequência geral única do item, obtida via `PegaID("CODLCSEQ")`. Usada para correlacionar o item com eventos/XML enviados ao site | `lcasam.prg:4329, 4316` |
| NSEQ | NUMBER(2) | Sim | Sequência do produto dentro da lista (posição do item). Compõe o índice 4 junto com `NCODLST+NCOD` | `internet.prg:5427` (`// str(ncodlst,6)+ncod+str(nseq,2)`) |
| NSEQSITE | NUMBER | Sim | Sequência do item no site de e-commerce (referência externa) | `lcasam.prg:8985` |
| NCODSITE | NUMBER(6) | Sim | Código do item vindo do site (espelha `LSTCOBS->BCODSITE` no momento da criação) | `lcasam.prg:4330, 9017` |
| NCOD | CHAR(14) | Não | Código do produto (FK para `ECADMAT`/`MAT`). Também usado como parte de índices (padded/truncado a 14) | `lcasam.prg:6904`, `ganlib1.prg:14378` |
| NCODTABOR | CHAR(?) | Sim | Código da tabela de venda de origem do item (espelha `FRSAID->STABORIG`/`hRegFrs:staborig`) | `monitorlc.prg:1979,2019,2269` |
| NTAB | CHAR(2) | Não | Código da tabela de venda associada ao item. Valor fixo `"LC"` enquanto o item está apenas na lista (não vinculado a pedido); passa a receber o código real da tabela de venda quando o item é efetivamente vendido/vinculado a um `FCARPED` | `lcasam.prg:4325, 6907, 9011`; `ganlib1.prg:21627` |
| NPED | NUMBER(7) | Sim | Número do pedido de venda (`FCARPED->CPED`) ao qual o item foi vinculado após a compra | `lcasam.prg:1814-1816, 7253` |
| RECPED | NUMBER (RECNO/ponteiro legado) | Sim | Ponteiro de registro (`RECNO()`) do `FCARPED` correspondente — herança do DBF, usado via `DbGoto` | `gan_1.prg:36323` [INFERÊNCIA — semântica de ponteiro legado, pouco confiável após migração Oracle] |
| NPRES | CHAR(6) | Sim | Código do cliente "presenteador" (quem efetivamente comprou/pagou o presente), FK para `SCADGER->RCOD`. Alimentado a partir de `FCARPED->CPRES` / `FCPED_AT->CPRES` | `monitorlc.prg:1965-1968`, `lcasam.prg:63, 1810, 2452` |
| NNOIVO | CHAR(6) | Sim | Código do noivo, FK para `SCADGER->RCOD` | `lcasam.prg:2257, 4321, 6905` |
| NNOIVA | CHAR(6) | Sim | Código da noiva, FK para `SCADGER->RCOD` | `lcasam.prg:2258, 4322, 6906` |
| NDTC | DATE | Sim | Data do casamento (espelha `LSTCOBS->BDTC` no momento da criação do item) | `lcasam.prg:4323, 9009` |
| NQTE | NUMBER | Não | Quantidade do produto no item | `lcasam.prg:4327, 6910` |
| NPRECO | NUMBER(13,2) | Sim | Preço do produto na venda; atualizável via `UPDATE LSTCASAM SET NPRECO=?...` | `lcasam.prg:912` |
| NENC_CP | NUMBER(13,2) | Sim | Encargo de compra unitário do item (espelha `FRSCOMP->RSENC_UNIT`/`hRegFrs:rsenc_unit`) — usado em cálculo de valor total do presente (`npreco+nenc_cp`) | `monitorlc.prg:2159, 2247`; `gan_89.prg:46339` |
| NNF | NUMBER(6) | Sim | Número da nota fiscal de venda original do item | `lcasam.prg:69, 8905` |
| NSERIE | CHAR(2) | Sim | Série da nota fiscal de venda original | `lcasam.prg:8905` |
| NDTNF | DATE | Sim | Data de emissão da nota fiscal de venda | `lcasam.prg:2896, 8905` |
| NFIL | CHAR(2) | Sim | Filial onde ocorreu a venda/movimentação do item | `lcasam.prg:1673-1677, 8907` |
| NFILNFVF | CHAR(2) | Sim | Filial da nota fiscal de venda/fatura (usada para localizar a NF original e validar SEFAZ) | `lcasam.prg:1674, 1716, 7242` |
| NNFR4 | NUMBER(6) | Sim | Número da nota "R4" — nota de remessa/transferência interna entre filiais associada ao item (antes da entrega final) | `ganlib2.prg:2865-2934`; `lcasam.prg:881` (comentário "NF.R4") |
| NSERIE_R4 | CHAR(2) | Sim | Série da nota R4 | `ganlib2.prg:2882, 2934` |
| NDTR4 | DATE | Sim | Data de emissão da nota R4 | `ganlib2.prg:2881, 2933` |
| NNFD4 | CHAR/NUMBER (truncado a 6 dígitos) | Sim | Número da nota de devolução/entrada referente à nota R4 (`ERENT->TDOCEXT` ou `FRSAID->SNFENTR`) | `ganlib2.prg:2997-3006` |
| NSERIE_D4 | CHAR(2) | Sim | Série da nota D4 | `ganlib2.prg:3000, 3006` |
| NDTD4 | DATE | Sim | Data da nota D4 | `ganlib2.prg:2999` |
| NNFD5 | NUMBER(6) | Sim | Número da nota de devolução/entrada referente à nota de remessa final (R5/`NNFREM`) | `ganlib2.prg:3140-3153` |
| NSERIE_D5 | CHAR(2) | Sim | Série da nota D5 | `ganlib2.prg:3153` |
| NNFREM | NUMBER(6) | Sim | Número da nota de **remessa final ("R5")** — nota que efetivamente entrega o produto ao casal (pode ser diferente da nota de venda original, `NNF`) | `lcasam.prg:882, 1817-1818, 7899` |
| NSERIE_REM | CHAR(2) | Sim | Série da nota de remessa (R5) | `lcasam.prg:7899` (campo `NSERIE` reaproveitado em outros contextos; nome de coluna real inferido como `NSERIE_REM` a partir do padrão `NSERIE_R4`/`NSERIE_D4`) [INFERÊNCIA] |
| NDTREM | DATE | Sim | Data de emissão da nota de remessa (R5) | `lcasam.prg:882` |
| NNFDV | NUMBER(6) | Sim | Número da nota fiscal de **devolução** do item (DV) | `lcasam.prg:2555, 8905, 8908` |
| NDTNFDV | DATE | Sim | Data da nota de devolução | `lcasam.prg:886, 8906` |
| NFILDV | CHAR(2) | Sim | Filial da nota de devolução | grep `lstcasam->nfildv` [INFERÊNCIA — só encontrado na listagem de campos únicos, sem contexto de uso rico] |
| NAF | NUMBER(6) | Sim | Número da Autorização de Faturamento/Entrega (AF) gerada para o item, via `PegaID("AF")` | `lcasam.prg:1907, 1927, 1952`; `ganlib3.prg:1052` |
| NDTAF | DATE | Sim | Data em que a AF foi gerada | `lcasam.prg:1927`; `ganlib3.prg:1056` |
| NGER_AF | LOGICAL | Sim | Flag indicando que a AF já foi gerada para este item | `lcasam.prg:1912, 1926`; `ganlib3.prg:1055` |
| NAUTORIZ | CHAR | Sim | Nome do usuário (ou "site") que autorizou a entrega | `lcasam.prg:1822`; `ganlib3.prg:1054` |
| NORIGEM | CHAR(1) | Sim | Origem da autorização: `"S"` = Site, outro valor = Loja (usado também como default `"G"` = Gerado/manual em `LSTSTATUS->ORIGEM`) | `lcasam.prg:1823`; `ganlib3.prg:1057, 1157` |
| NFAZ_RB | LOGICAL | Sim | Flag "Faz Reserva/Romaneio de Bipagem" — indica que a entrega foi autorizada e o item está apto a seguir o fluxo de separação/expedição | `lcasam.prg:1653-1661, 1821-1823`; `ganlib3.prg:1026-1058` |
| NDTE | DATE | Sim | Data de entrega autorizada/agendada do item | `lcasam.prg:1665, 1824, 1834`; `ganlib3.prg:1005, 1056` |
| NDTE1 | DATE | Sim | Data mínima da janela de entrega (fallback quando `NDTE` vazio) | `lcasam.prg:1665` |
| NDTE2 | DATE | Sim | Data máxima da janela de entrega (fallback quando `NDTE` vazio) | `lcasam.prg:1665` |
| NPERIODO | CHAR(10) | Sim | Período do dia para entrega (ex.: manhã/tarde) | `lcasam.prg:1840`; `ganlib4.prg:16823` |
| NDTFECH | DATE | Sim | Data de "fechamento"/processamento do item dentro do encerramento da lista | `lcasam.prg:1918-1922, 1929` |
| NCF | CHAR | Sim | Código da mensagem do cartão de felicitação impresso junto com o item, default `"0"` | `lcasam.prg:4332, 9016`; `ganlib1.prg:67128` |
| NCFIMP | LOGICAL | Sim | Flag indicando que o cartão de felicitação já foi impresso | `ganlib1.prg:67142` |
| NCANC | LOGICAL | Sim | Flag de item cancelado | `lcasam.prg:4333` |
| NDTCANC | DATE | Sim | Data do cancelamento do item | `lcasam.prg:73` |
| NTROCA | LOGICAL | Sim | Flag indicando que o item é resultado de uma troca | `ganlib3.prg:1073` (via `lcasam.prg:2017`) |
| NAVULSO | LOGICAL | Sim | Flag indicando entrega/AF "avulsa" (fora do fluxo padrão de encerramento da lista) | `lcasam.prg:1052-1058, 2017`; `ganlib3.prg:1053, 1073` |
| NVEND | CHAR(?) | Sim | Código do vendedor associado ao item | grep `lstcasam->nvend` [INFERÊNCIA — nome sugere "vendedor", sem contexto adicional localizado] |
| NUSER | CHAR | Sim | Usuário que cadastrou o item (`"LST PADRAO"` quando gerado automaticamente a partir de lista padrão, ou `LSTCOBS->BUSER`, ou `SEN_NOME`) | `lcasam.prg:4326, 6912, 9012` |
| NCODMENS | NUMBER(15) | Sim | Código de mensagem — **campo presente apenas em código comentado** (`// AAdd(aField,...)`), não usado em produção nas versões atuais | `ganlib3.prg:46208, 46348` [INFERÊNCIA — campo possivelmente legado/obsoleto] |

### Índices (ordens `DbSetOrder`, reconstruídos a partir de `DbSeek`)

| Ordem | Chave (composição inferida) | Uso |
|---|---|---|
| 1 | (não plenamente identificada — `DbSetOrder(1)` usado antes de operações de navegação simples) | `gan_1.prg:36997` |
| 2 | `NNOIVA` | Busca de itens da lista pelo código da noiva (confirmado: após `DbSeek(gcli)`, checa `lstcasam->nnoiva==gcli`) | `extrai_garantias.prg:321,817` |
| 3 | `NCODLST(6) + NCOD(14) + NPED(7)` (aceita busca parcial só por `NCODLST`) | `edifat.prg:850-851`, `ganlib1.prg:67258,67270` |
| 4 | `NCODLST(6) + NCOD(14) + NSEQ(2)` — confirmado por comentário explícito | `internet.prg:5427` |
| 5 | `NTAB + NPED(7)` | `ger_extrvend.prg:604` |

### Relacionamentos
- NCODLST → LSTCOBS.BCODLST — item pertence a uma lista/cabeçalho de casamento
- NNOIVO → SCADGER.RCOD — cliente noivo
- NNOIVA → SCADGER.RCOD — cliente noiva
- NPRES → SCADGER.RCOD — cliente que efetivamente comprou/presenteou (presenteador)
- NCOD → ECADMAT.MCOD (alias MAT) — produto do presente
- NPED → FCARPED.CPED (+ NEMP/NFIL/NTAB) — pedido de venda vinculado
- NNF/NSERIE/NFILNFVF → FRSAID (nota fiscal de venda original)
- NNFR4/NSERIE_R4 → FRSAID (nota de remessa/transferência interna "R4")
- NNFREM/NSERIE_REM → FRSAID (nota de remessa final "R5" ao cliente)
- NNFDV/NNFD4/NNFD5 → FRSAID/ERENT (notas de devolução/entrada correspondentes)
- NAF → chave da Autorização de Faturamento (também gravada em LSTSTATUS.NAF)

### Rotinas .prg relevantes
- `lcasam.prg` — rotina principal de CRUD/UI da Lista de Casamento (cadastro de itens, encerramento, autorização de entrega, impressão de cartão, browses de consulta). ~9800 linhas, é o núcleo do módulo.
- `monitorlc.prg` — monitor que sincroniza vendas do PDV/pedidos (`FCARPED`/`FCPED_AT`/`FRSAID`) com os itens da lista (`NPRES`, `NCF`, `NCODTABOR`, `NENC_CP`).
- `ganlib1.prg`, `ganlib2.prg`, `ganlib3.prg` — bibliotecas com funções de negócio: geração de AF (`GravaStatusAF`, `EfetivarAF` em `ganlib3.prg`), controle de notas R4/D4/R5/D5 (`ganlib2.prg` ~linha 2860-3160), impressão/exportação de cartão (`ganlib1.prg` ~linha 67110-67150).
- `extlstcasam.prg` — extração/exportação de dados da lista para integração externa.
- `internet.prg` — geração de AF vinda do site e fila de status (`LSTSTATUS`).
- `reimporta_listas_casamento.prg` / `reimporta_lc.prg` — reprocessamento/reimportação de listas com base em `bsituacao=1` e `bbloq`.
- `extrai_garantias.prg` — extração de garantias que usa `LSTCASAM` para determinar filial/nota de entrega quando o serviço (`FRSERV`) está vinculado a uma lista (`GTAB=="LC"`).
- `caixa.prg`/`caixa_lib.prg` — PDV: consulta de listas no momento da venda (via `LSTCOBS`, que referencia indiretamente os itens).

### Observações / Inferências assumidas
- Não existe um `DbCreate`/DDL para `LSTCASAM` no código-fonte; a tabela já existe no Oracle e é acessada via SQL dinâmico (`Query()`/`QueryH()`) e via camada de compatibilidade DBF→Oracle (`Tb()`, `xcompathb.prg`). Todos os tipos são inferidos por uso (`Str(campo,N)`, `PadR(campo,N)`, comparação com `.T./.F.`, `CtoD`/`DtoS`).
- O campo `SR_RECNO` é uma característica da camada de compatibilidade (pseudo-coluna Oracle `ROWID` convertida em número, ou sequência) usada para simular o comportamento de `RECNO()` do DBF original — ver comentário "CH0134311 (Golden Friday Murozaki)" em vários pontos de `lcasam.prg`.
- O ciclo de vida fiscal do item (NF venda → NF R4 transferência → NF R5 remessa final → eventuais NF D4/D5/DV de devolução) é uma peculiaridade forte deste negócio (entrega de presente pode não sair fisicamente da mesma filial da venda) e foi documentado com base em código real de negócio (`ganlib2.prg`), não apenas no nome dos campos.
- `NTAB = "LC"` como valor fixo na criação do item é a forma pela qual o sistema sinaliza "produto ainda não vinculado a um pedido de venda real" — quando o item é de fato comprado, presume-se (não confirmado 100%) que `NTAB` possa ser atualizado para o código real da tabela de venda, dado o uso de `NTAB` combinado com `NPED` no índice 5 e em buscas de `FCARPED`.

---

## LSTCOBS
**Propósito de negócio:** Tabela de **cabeçalho** da Lista de Casamento — um registro por casal/lista, contendo dados do casal, data do casamento, endereço de entrega dos presentes, situação da lista (ativa/encerrada) e metadados de cadastro/venda. Cada `LSTCASAM` (item) referencia um `LSTCOBS` (cabeçalho) por `BCODLST`.
**Prefixo de campos:** `B`
**Chave de consulta / índice principal:** `BCODLST` (índice 3); também consultável por `BNOIVO` (índice 1) ou `BNOIVA` (índice 2)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| BCODLST | NUMBER(6) | Não | Código da lista (chave lógica, gerado por `PegaID`/sequência `CODLCSEQ`-like) | `lcasam.prg:4263, 6766` |
| BNOIVO | CHAR(6) | Sim | Código do cliente noivo, FK `SCADGER.RCOD` | `lcasam.prg:2257, 4275`; índice 1 |
| BNOIVA | CHAR(6) | Sim | Código do cliente noiva, FK `SCADGER.RCOD` | `lcasam.prg:2258, 4276`; índice 2 |
| BDTC | DATE | Sim | Data do casamento | `lcasam.prg:2011, 4277` |
| BDTG | DATE | Sim | Data de geração/cadastro da lista | `lcasam.prg:4264` |
| BVEND | CHAR(7) | Sim | Código do vendedor que cadastrou a lista | `lcasam.prg:4265`; `ger_extrvend.prg:595,680` |
| BFIL | CHAR(2) | Sim | Filial de cadastro da lista | `lcasam.prg:4266`; `gan_89.prg:46142` |
| BSITUACAO | NUMBER(1) | Sim | Situação da lista: `1`=Ativa (default na criação), `2`=(intermediária, verificada 10 dias após casamento em `lcasam_af.prg`), `4`=Encerrada, `5`=usado em relatórios como "E" (Encerrada) vs "A" (Ativa) | `lcasam.prg:1886,1937,4267`; `lcasam_af.prg:87`; `ganlib3.prg:43571,43625`; `api-wedding.prg:114` |
| BDTENCERRA | DATE | Sim | Data de encerramento da lista; default `BDTC+10` na criação (regra: só pode encerrar 10 dias após o casamento) | `lcasam.prg:1890-1893, 1938, 4268, 4288` |
| BUSER | CHAR | Sim | Usuário que cadastrou a lista | `lcasam.prg:4269, 6912` |
| BCONTAGC | CHAR/NUMBER | Sim | Conta de crédito vinculada (RFS35955 — Gestão de Crédito da Lista de Casamento) | `lcasam.prg:4304` |
| BNOVALC | NUMBER/LOGICAL | Sim | Flag/indicador de "Nova Lista de Casamento" (RFS36241 — novo modelo de processo); `0` = modelo antigo, `>0` = novo modelo | `lcasam.prg:708, 1314, 7924, 8872` |
| BOBS1 | CHAR(40) | Sim | Campo de observação livre 1 — reservado ("falta definir" no código) | `lcasam.prg:4278` |
| BOBS2 | CHAR(40) | Sim | Campo de observação livre 2 — reservado | `lcasam.prg:4279` |
| BOBS3 | CHAR(40) | Sim | Campo de observação livre 3 — reservado | `lcasam.prg:4280` |
| BDTE1 | DATE | Sim | Reservado/não implementado no fluxo atual ("falta definir") | `lcasam.prg:4281` |
| BDTE2 | DATE | Sim | Reservado/não implementado | `lcasam.prg:4282` |
| BDTE3 | DATE | Sim | Reservado/não implementado | `lcasam.prg:4283` |
| BBRINDE | LOGICAL | Sim | Indicador de brinde — reservado ("falta definir") | `lcasam.prg:4284` |
| BFAX_EMAIL | CHAR(1) | Sim | Preferência de contato: `"E"` = e-mail (default), outro valor possivelmente fax | `lcasam.prg:4285`; `ganlib1.prg:67154` |
| BSENHA | CHAR(10) | Sim | Senha de acesso do casal à lista (portal do site) — reservado ("falta definir") | `lcasam.prg:4286` |
| BMSGCONV | CHAR(1) | Sim | Flag de mensagem de convite — reservado ("falta definir") | `lcasam.prg:4287` |
| BIGREJA | CHAR | Sim | Nome/local da igreja da cerimônia | `lcasam.prg:4289`; `ganlib3.prg:46072` ("IGREJA") |
| BLOCALFEST | CHAR | Sim | Local da festa | `lcasam.prg:4290`; `ganlib3.prg:46075` ("LOCAL_FESTA") |
| BENDET | CHAR | Sim | Endereço de entrega formatado como texto único (`Tipo. Logradouro, Número Complemento`) — campo legado de exibição, redundante com os campos estruturados abaixo | `lcasam.prg:4291`; usado em relatórios (`lstcasam.prg:3295` como `cBairet`, ver também `BENDREF`) |
| BTIPOLOGR | CHAR | Sim | Tipo de logradouro do endereço de entrega (Rua, Av., etc.) | `lcasam.prg:4297, 3322`; `ganlib2.prg:75190` |
| BLOGR | CHAR | Sim | Logradouro (nome da rua) do endereço de entrega | `lcasam.prg:4298, 3323` |
| BNUMERO | CHAR/NUMBER | Sim | Número do endereço de entrega | `lcasam.prg:4299, 3324`; `ganlib1.prg:14095`; `ganlib3.prg:46087` |
| BCOMPLEM | CHAR | Sim | Complemento do endereço de entrega | `lcasam.prg:4300, 3325` |
| BBAIRET | CHAR | Sim | Bairro de entrega | `lcasam.prg:4292, 3295, 3326` |
| BCIDET | NUMBER(6) | Sim | Código da cidade de entrega, FK `SCADCID.DCOD` | `lcasam.prg:694, 1663, 1878, 1984, 3296, 4293, 6650` |
| BCIDADE | CHAR | Sim | Nome da cidade (texto denormalizado, preenchido a partir de `SCADCID->DCID` no momento do cadastro) | `lcasam.prg:4295`; `loja.prg:14521` |
| BCEPET | CHAR(9) | Sim | CEP de entrega | `lcasam.prg:3317, 3320, 4294` |
| BUF | CHAR(2) | Sim | UF da lista/entrega | `lcasam.prg:4296`; `ganlib3.prg:44308` |
| BENDREF | CHAR | Sim | Ponto de referência do endereço de entrega | `lcasam.prg:3318, 4301` |
| BTIPIMOENT | CHAR | Sim | Tipo de imóvel de entrega (casa/apartamento) — incluído por PR12561_002 | `lcasam.prg:4302, 4931, 4941` |
| BCODSITE | NUMBER(6) | Sim | Código da lista no site de e-commerce | `lcasam.prg:4330`; `ganlib3.prg:46009, 46488` |

### Índices (ordens `DbSetOrder`)

| Ordem | Chave | Uso |
|---|---|---|
| 1 | `BNOIVO` | `caixa_lib.prg:28785, 28857` |
| 2 | `BNOIVA` | `caixa_lib.prg:28787, 28859` |
| 3 | `BCODLST` | `caixa.prg:2681,2689,3499,3507,10781`; `caixa_lib.prg:8149,8805,20232,21678,22650,30436,34775,36948`; `caixa_ecf.prg:6696` |

### Relacionamentos
- BNOIVO → SCADGER.RCOD — cliente noivo
- BNOIVA → SCADGER.RCOD — cliente noiva
- BCIDET → SCADCID.DCOD — cidade de entrega
- BFIL → GANEMP (filial da empresa)
- BVEND → cadastro de vendedores (código de vendedor)
- BCODLST ← LSTCASAM.NCODLST — 1 lista possui N itens (relação 1:N)
- BCODLST ← LSTCASAM.NCODSITE (herdado na criação do item)

### Rotinas .prg relevantes
- `lcasam.prg` — cadastro, encerramento (`BSITUACAO=4`) e manutenção do cabeçalho da lista (função em torno da linha 4245-4307 é a rotina central de gravação de `LSTCOBS`).
- `caixa.prg` / `caixa_lib.prg` / `caixa_ecf.prg` — PDV: localizam a lista pelo código (`BCODLST`) ou pelo cliente (`BNOIVO`/`BNOIVA`) durante a venda, para vincular o pagamento/produto à lista.
- `api-wedding.prg` — API que atualiza `BSITUACAO` (integração externa/site).
- `ganlib3.prg` — exportação de dados da lista para XML (`GeraXML`), incluindo igreja, local da festa, endereço, código do site.
- `ger_extrvend.prg` — relatório de extração por vendedor (`BVEND`).
- `gan_89.prg` — relatórios gerenciais que cruzam `LSTCOBS`/`LSTCASAM` com `GANEMP` (filial) e `FRSAID` (nota fiscal).
- `lcasam_af.prg` — regra dos "10 dias após o casamento" para liberar autorizações de entrega avulsas (`BSITUACAO==2`).

### Observações / Inferências assumidas
- Vários campos (`BOBS1..3`, `BDTE1..3`, `BBRINDE`, `BSENHA`, `BMSGCONV`) são explicitamente marcados no próprio código-fonte com o comentário `//// falta definir`, ou seja, foram criados na estrutura da tabela mas nunca tiveram sua regra de negócio implementada — documentados aqui como existentes na tabela, porém sem uso funcional confirmado.
- `BENDET` parece ser um campo de exibição/relatório legado (endereço concatenado em texto único), coexistindo com os campos estruturados (`BTIPOLOGR`, `BLOGR`, `BNUMERO`, etc.) que representam o mesmo endereço de forma normalizada — possível duplicação por herança de versões antigas do sistema.
- Não foi encontrado campo de UF específico para o endereço de entrega distinto de `BUF`; presume-se que `BUF` sirva tanto para "UF da lista" (rótulo usado em tela) quanto para a UF do endereço de entrega [INFERÊNCIA].

---

## LSTSTATUS
**Propósito de negócio:** Fila/log de eventos de **status de Autorização de Faturamento (AF)** gerados para itens de listas de casamento, destinada à integração com o site de e-commerce. Cada gravação de AF em `LSTCASAM` gera um registro correspondente aqui (via `GravaStatusAF()`), que fica pendente até ser "enviado" (`ENVIADO`) para o site; registros antigos (>30 dias) são expurgados.
**Prefixo de campos:** nenhum prefixo fixo (nomes descritivos diretos: `CODLISTA`, `PRODUTO`, etc.)
**Chave de consulta / índice principal:** Índice 1 = `ENVIADO` (fila de pendências); Índice 2 = `DATA` (para expurgo por idade)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CODLISTA | NUMBER(6) | Não | Código da lista (= `LSTCASAM.NCODLST`) | `ganlib3.prg:1139` |
| PRODUTO | CHAR(14) | Não | Código do produto (= `LSTCASAM.NCOD`) | `ganlib3.prg:1140` |
| SEQUENCIA | NUMBER(2) | Sim | Sequência do item na lista (= `LSTCASAM.NSEQ`) | `ganlib3.prg:1141` |
| STATUSAF | CHAR(1) | Sim | Código do status da AF (`"1"`=confirmada, `"6"`=cancelada por falta de pack, ver `GravaStatusAF` chamadas) | `ganlib3.prg:981,998,1007,1060,1142` |
| DESCPROD | CHAR | Sim | Descrição do produto (`MAT->MDESC` no momento da geração) | `ganlib3.prg:1143` |
| PRECO | NUMBER(13,2) | Sim | Preço do item (= `LSTCASAM.NPRECO`) | `ganlib3.prg:1144` |
| PEDIDO | NUMBER(7) | Sim | Número do pedido (= `LSTCASAM.NPED`) | `ganlib3.prg:1145` |
| PRESENTE | CHAR | Sim | Nome do presenteador (`SCADGER->RNOM` do cliente `LSTCASAM.NPRES`) | `ganlib3.prg:1146` |
| NOTA | NUMBER(6) | Sim | Número da nota fiscal (= `LSTCASAM.NNF`) | `ganlib3.prg:1147` |
| FILNOTA | CHAR(2) | Sim | Filial da nota (= `LSTCASAM.NFILNFVF`) | `ganlib3.prg:1148` |
| SERIE | CHAR(2) | Sim | Série da nota (= `LSTCASAM.NSERIE`) | `ganlib3.prg:1149` |
| DATANF | DATE | Sim | Data da nota fiscal (= `LSTCASAM.NDTNF`) | `ganlib3.prg:1150` |
| NAF | NUMBER(6) | Sim | Número da AF (de `LSTCASAM.NAF`, ou número informado pelo site quando `LSTCASAM.NAF` está vazio) | `ganlib3.prg:1151-1155` |
| DATAENTR | DATE | Sim | Data de entrega autorizada (= `LSTCASAM.NDTE`) | `ganlib3.prg:1156` |
| ORIGEM | CHAR(1) | Sim | Origem da autorização (`"S"`=Site, `"G"`=Gerado/manual, default `"G"` quando vazio) | `ganlib3.prg:1157` |
| DATA | DATE | Não | Data de geração do registro de status (usada para expurgo após 30 dias) | `ganlib3.prg:1158`; `internet.prg:5622,5655` |
| HORA | CHAR(6) | Sim | Hora de geração (`HHMMSS`, sem separador) | `ganlib3.prg:1159` |
| ENVIADO | CHAR(1) | Sim | Flag de envio ao site: `" "` (espaço) = não enviado, `"S"` = enviado | `ganlib3.prg:1160`; `internet.prg:5613,5625-5645` |

### Índices (ordens `DbSetOrder`)

| Ordem | Chave | Uso |
|---|---|---|
| 1 | `ENVIADO` | Fila de pendências de envio ao site — `internet.prg:5625` |
| 2 | `DATA` | Expurgo de registros com mais de 30 dias — `internet.prg:5652-5659` |

### Relacionamentos
- CODLISTA → LSTCASAM.NCODLST / LSTCOBS.BCODLST
- PRODUTO → ECADMAT (produto)
- PEDIDO → FCARPED.CPED
- NAF → LSTCASAM.NAF (mesma AF)

### Rotinas .prg relevantes
- `ganlib3.prg` — função `GravaStatusAF()` (linha ~1112-1165), responsável por criar cada registro de status a partir do estado atual de `LSTCASAM`.
- `internet.prg` — processa a fila (`ENVIADO=" "`), monta e envia XML (`GeraXML(nTIPO_AUTORIZACAO_FATURACAO,...)`) para o site, marca `ENVIADO="S"`, e expurga registros com mais de 30 dias (linhas ~5607-5660).

### Observações / Inferências assumidas
- Tabela funciona como **fila de integração assíncrona** (padrão outbox): grava eventos de mudança de status de AF e um processo separado (`internet.prg`) consome e envia ao site, com retenção de 30 dias. Ambiente Oracle usa `SELECT ... WHERE ENVIADO IS NULL` (variante Oracle) enquanto o modo DBF legado usa `ENVIADO = " "` — mesma semântica, representações diferentes.
- Não foram localizados índices adicionais além dos dois documentados; a tabela é pequena/transitória por natureza (expurgo constante).

---

## FRSERV
**Propósito de negócio:** Cabeçalho de **Serviços Vendidos** (não exclusivo de Lista de Casamento — atende qualquer venda de serviço: garantia estendida, seguro, suporte digital/NIO, instalação, FastPrime, etc.). É referenciada pelo domínio de Lista de Casamento porque um dos tipos de tabela de venda de serviço é `GTAB=="LC"`, i.e., serviços vendidos vinculados a uma lista de casamento (ex.: garantia estendida de um produto da lista). Também é a origem dos dados para emissão de NFSe (`FNFSERV`/`FNFSCOMP`), conforme já documentado no consolidado de análises.
**Prefixo de campos:** `G`
**Chave de consulta / índice principal:** `GCHAVESERV` (índice 4, "chave do serviço", 7-9 dígitos conforme evolução do sistema) é a chave lógica mais usada para correlacionar com `FNFCONTR->NCHAVESRV` (nota fiscal de serviço).

### Campos (subconjunto confirmado por uso; tabela é ampla — 90+ campos observados)

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| GEMP | NUMBER(1) | Não | Empresa | Consolidado (`_consolidado_analises_legadas.md:8226`); índices 1/3/8 |
| GFIL | CHAR(2) | Não | Filial de venda do serviço | Consolidado `:8227`; índices 1/5/7/8 |
| GFIL_NFSRV | CHAR(2) | Sim | Filial de emissão da NFSe (pode diferir da filial de venda) | Consolidado `:8228` |
| GCERT | NUMBER(7) | Não | Número do certificado do serviço — chave alternativa (índice 3: `GEMP+GCERT`) | Consolidado `:8225`; `bi_exporta_tabelas.prg:260` (`query: "gemp = ? AND gcert = ?"`) |
| GCHAVESERV | NUMBER(7 a 9) | Não | Chave única do serviço (índice 4); relaciona com `FNFCONTR->NCHAVESRV` (1 serviço → N notas fiscais) | Consolidado `:1351,1501-1505`; `bi_exporta_tabelas.prg:249` (`query: "gchaveserv = ?"`) |
| GCODS | CHAR(2) | Sim | Código do tipo de serviço | Consolidado `:8229` |
| GSERV | CHAR(1) | Não | Tipo de serviço: `Y`=Suporte Digital, `X`=FastPrime, `N`=NIO, `S`=Seguro, `Q`/`V`=RF/Quebra (RFS35459/37018) | Consolidado `:8230,2046`; `caixa_lib.prg:30581` |
| GSUBCOD | CHAR(1) | Sim | Subcódigo do serviço (compõe índice 7: `GEMP+GFIL+GSUBCOD+GPED`) | `caixa_lib.prg:30575` (`"H"+PadL(cPed,7)`) |
| GTAB | CHAR(2) | Sim | Código da tabela de negócio; `"LC"` identifica serviço vendido vinculado a uma Lista de Casamento | `extrai_garantias.prg:318,815`; consolidado `:8462` |
| GVRSERV | NUMBER(13,2) | Sim | Valor do serviço | Consolidado `:8231` |
| GCLI | CHAR(6) | Sim | Cliente comprador do serviço, FK `SCADGER.RCOD` | Consolidado `:8235`; `extrai_garantias.prg:321,817` (usado como chave do índice 2 de `LSTCASAM`, mas aqui é o próprio campo de `FRSERV`) |
| GPED | NUMBER(7) | Sim | Pedido de venda vinculado | `extrai_garantias.prg` (`hRegfrserv:gped`); compõe índice 8 |
| GDTVENGAR | DATE | Sim | Data de vencimento da garantia | Consolidado `:8232` |
| GNIOAGENDA | LOGICAL | Sim | Indica se é NIO agendado | Consolidado `:8233` |
| GTABVND | CHAR | Sim | Tabela de venda (variante) | grep `frserv->gtabvnd` [INFERÊNCIA] |
| GTIPOVDA | CHAR | Sim | Tipo de venda | grep `frserv->gtipovda` [INFERÊNCIA] |
| GNF | NUMBER(6) | Sim | Número da nota fiscal associada (compõe índice 1) | `caixa_lib.prg:22650` padrão análogo a `FRSAID->(scli+sfil+str(snumdoc,6)+sserie)` |
| GNSERIE | CHAR(2) | Sim | Série da nota fiscal | grep `frserv->gnserie` |
| GSTATUS | CHAR(1) | Sim | Status do serviço; `"C"` = Cancelado | `caixa_lib.prg:30577` |
| GDTTCANC | DATE | Sim | Data/hora do cancelamento (verificado com `Empty()` antes de permitir novo cancelamento) | `caixa_lib.prg:30576-30578` |
| GDTCANCCX | DATE | Sim | Data de cancelamento no caixa | `caixa_lib.prg:30583` |
| GUSUARCAN | CHAR | Sim | Usuário que cancelou | `caixa_lib.prg:30584` |
| GENVSTATUS | CHAR | Sim | Status de envio (integração RSA/seguradora) — limpo em cancelamento de seguro | `caixa_lib.prg:30580` |
| GDTTFAT | DATE | Sim | Data de faturamento (provável campo usado no índice 2: `GEMP+DTOS(data)`) | `baixa_gi.prg:167`, `extrai_vendas_98.prg:127` [INFERÊNCIA — nome exato do campo de data do índice 2 não confirmado por citação direta; `GDTTFAT` é o candidato mais consistente com o padrão de nomes `GDTT*`] |
| GDTTPG | DATE | Sim | Data de pagamento | grep `frserv->gdttpg` |
| GDTTPANT | DATE | Sim | Data de pagamento anterior | grep `frserv->gdttpant` |
| GDTTANU | DATE | Sim | Data de anulação | grep `frserv->gdttanu` |
| GDTPGIN / GDTPGEND | DATE | Sim | Data de início/fim de pagamento | grep |
| GDTGARIN / GDTGAREND | DATE | Sim | Data de início/fim de garantia | grep — nomes sugerem período de garantia do serviço |
| GDTSEGIN / GDTSEGEND | DATE | Sim | Data de início/fim de seguro | grep |
| GDTENVGAR / GHRENVGAR | DATE/CHAR | Sim | Data/hora de envio da garantia (integração) | grep |
| GDTENVSEG / GHRENVSEG | DATE/CHAR | Sim | Data/hora de envio do seguro (integração) | grep |
| GHRVENGAR | CHAR | Sim | Hora de vencimento da garantia | grep |
| GVEND | CHAR | Sim | Vendedor | grep |
| GCOMISV / GCOMISR | NUMBER | Sim | Comissão do vendedor / representante | grep |
| GVRPROD | NUMBER(13,2) | Sim | Valor do produto associado ao serviço | grep |
| GVRICM / GVRIPI / GVRISS / GVRPIS / GVRCOFINS / GVRIOF | NUMBER(13,2) | Sim | Valores de impostos (ICMS/IPI/ISS/PIS/COFINS/IOF) do serviço | grep |
| GBCICM / GBASECM1 | NUMBER(13,2) | Sim | Base de cálculo de ICMS | grep |
| GVRENCARG / GALTENCARG | NUMBER(13,2) | Sim | Valor de encargos / alteração de encargos | grep |
| GVRSJUR | NUMBER(13,2) | Sim | Valor de juros do serviço | grep |
| GDESPFIN | NUMBER(13,2) | Sim | Despesa financeira | grep |
| GCLUCRO | NUMBER(13,2) | Sim | Lucro | grep |
| GCOND | CHAR | Sim | Condição de pagamento | grep |
| GPARC | NUMBER | Sim | Número de parcelas | grep |
| GTITPG | CHAR | Sim | Título de pagamento | grep |
| GVALREF | NUMBER(13,2) | Sim | Valor de referência | grep |
| GEMAILCLI / GINFEMAIL | CHAR | Sim | E-mail do cliente / flag informou e-mail | grep |
| GNUMCEL / GINFCEL | CHAR/LOGICAL | Sim | Número de celular / flag informou celular | grep |
| GDTAGENDA / GIDAGENDA | DATE/NUMBER | Sim | Data e ID de agendamento (NIO agendado) | grep — relacionado a `GNIOAGENDA` |
| GTURNO | CHAR | Sim | Turno do agendamento | grep |
| GFLAGCNT | CHAR/LOGICAL | Sim | Flag de contabilização | grep — análogo a `FNFSERV->FFLAGCTB` |
| GREP | CHAR | Sim | Código do representante | grep |
| GRPS | CHAR/NUMBER | Sim | Referência ao RPS (NFSe) | grep |
| GRQTOSITE / GPEDSITE | CHAR/NUMBER | Sim | Referência ao pedido/registro no site | grep |
| GNUMCX / GFILCX / GLANCCX / GLANCX | diversos | Sim | Dados do lançamento de caixa vinculado | grep |
| GCHAVECX | CHAR | Sim | Chave do lançamento de caixa | grep |
| GCHAVECANC | CHAR | Sim | Chave do cancelamento | grep |
| GCHAVEORIG / GCODORIG / GCODP | CHAR | Sim | Referências de origem (para serviços gerados a partir de outro) | grep |
| GCANCDIF | LOGICAL | Sim | Cancelamento diferido | grep |
| GCONF_BO / GNOTA_BO | CHAR | Sim | Confirmação/nota de "Boletim de Ocorrência"(?) [INFERÊNCIA — sigla BO não confirmada no código] | grep |
| GNOM | CHAR | Sim | Nome (provavelmente nome do cliente, denormalizado) | grep |
| GAXBENEF / GCLINFSERV / GCLIPG | CHAR | Sim | Beneficiário do serviço / cliente informado no serviço / cliente pagador | grep |
| GGCIDRES | CHAR | Sim | Cidade de residência (código) | grep |
| GEMBUT_CUP | CHAR/LOGICAL | Sim | Cupom embutido | grep |
| GPLN_PRIME | CHAR | Sim | Plano FastPrime | grep — relacionado a `GSERV=="X"` (FastPrime) |
| GPERPROLAB / GVALPROLAB | NUMBER | Sim | Percentual/valor de pró-labore | grep |
| GNUMCAMP | CHAR/NUMBER | Sim | Número de campanha | grep |
| GFILANT / GNFANT / GSERIEANT | diversos | Sim | Filial/NF/série "anterior" (histórico de alteração) | grep |
| GSEQ / GSEQGERAL | NUMBER | Sim | Sequência do serviço / sequência geral | grep |

### Índices (ordens `DbSetOrder`, reconstruídos)

| Ordem | Chave (composição inferida) | Uso |
|---|---|---|
| 1 | `GEMP(1) + GFIL(2) + <tipo serviço>(1) + GNF(6) + GCLI` | `caixa_lib.prg` diversos; `FrServ->(DbSetOrder(1),DbSeek(Str(sEmp,1)+sFil+cTipoSrv+Str(sNumDoc,6)+sCli))` |
| 2 | `GEMP(1) + <data, provável GDTTFAT>(8, DTOS)` | `baixa_gi.prg:167`; `extrai_vendas_98.prg:127`; `extrai_garantias.prg:123` |
| 3 | `GEMP(1) + GCERT(7)` — confirmado (`query: "gemp = ? AND gcert = ?"`) | `bi_exporta_tabelas.prg:260`; múltiplas ocorrências `DbSeek("1"+AllTrim(cCertificado))` |
| 4 | `GCHAVESERV (7 a 9 dígitos)` — confirmado (`query: "gchaveserv = ?"`) | `bi_exporta_tabelas.prg:249`; dezenas de ocorrências |
| 5 | `GCLI + GFIL + GNF(6) + GNSERIE` (aceita busca parcial por `GCLI+GFIL`) | `caixa_lib.prg` (`faginst->agcli+agfil`); `FRSAID->(scli+sfil+Str(snumdoc,6)+sserie)` |
| 7 | `GEMP + GFIL + GSUBCOD("H") + GPED(7)` | `caixa_lib.prg:30558,30575` |
| 8 | `GEMP(1) + GFIL(2) + GPED(7) + GTAB(2) + GSERV(1)` — confirmado por comentário explícito | `ganlib2.prg` (`// 08-str(gemp,1)+gfil+str(gped,7)+gtab+gserv`) |

### Relacionamentos
- GCLI → SCADGER.RCOD — cliente
- GCHAVESERV → FNFCONTR.NCHAVESRV — controle de notas fiscais de serviço (1:N)
- GTAB=="LC" ⇒ serviço vinculado a uma Lista de Casamento (via `GCLI`/`GPED`, correlacionado a `LSTCASAM.NPED`/`NNOIVA`/`NNOIVO`)
- GEMP/GFIL/GPED/GTAB → FCARPED (pedido de venda que originou o serviço)
- GCERT → FNFCONTR (via `nchavepago`)

### Rotinas .prg relevantes
- `extrai_garantias.prg` — extração de garantias; quando `GTAB=="LC"`, consulta `LSTCASAM` (ordem 2, por `GCLI`) para determinar filial/nota de entrega correta do produto vinculado ao serviço.
- `ganlib1.prg` / `ganlib3.prg` / `ganlib4.prg` — geração e cancelamento de NFSe a partir de `FRSERV` (`RpsXml()`, `CancServNFServ()`, `RetornoNFSeNormal()` — já documentadas em detalhe no consolidado de análises).
- `caixa_lib.prg` — cancelamento de serviço no PDV (função em torno da linha 30536-30575, índice 7).
- `bi_exporta_tabelas.prg` — configuração declarativa de exportação de `FRSERV`/`FRSERV_C` para BI, com definição explícita de ordens/chaves/queries (fonte mais confiável para os índices 3 e 4).
- `caixa_at.prg` / `caixa_ecf.prg` — emissão da venda de serviço no PDV/ECF/SAT.

### Observações / Inferências assumidas
- `FRSERV` é uma tabela **compartilhada por todo o módulo de vendas de serviços** (garantia estendida, seguro, suporte digital, FastPrime, etc.), não exclusiva da Lista de Casamento. Ela entra neste domínio apenas pelo relacionamento `GTAB=="LC"`.
- Dado o grande número de campos (90+) e o fato de não ser o foco central deste domínio, os campos foram documentados com o nível de confiança que o grep permitiu: campos com uso rico em lógica de negócio (cancelamento, chaves de índice, tipos de serviço) foram detalhados; campos que apareceram apenas na listagem de `ALIAS->CAMPO` sem contexto adicional relevante foram marcados `[INFERÊNCIA]` com tipo/descrição baseados no padrão de nomenclatura.
- Os campos `RVCANCELADO`, `RVDTDOC`, `RVFIL`, `RVNF`, `RVSERIE` aparecem sob o alias `frserv->` apenas em `ganaudit.prg`, um único arquivo de auditoria; é provável que, nesse contexto específico, `frserv` seja um alias reaproveitado para o resultado de uma consulta/`UNION` com colunas renomeadas, e não campos reais da tabela física `FRSERV`. Não foram incluídos na tabela de campos por baixa confiança.

---

## EFHPROD
**Propósito de negócio:** **Ficha de Homologação de Produto** — tabela de dados fiscais, físicos e de aprovação cadastral de cada produto (NCM, CEST, ICMS-ST, IPI, dimensões/cubagem, garantia, workflow de aprovação multi-departamental). Não é exclusiva da Lista de Casamento; entra neste domínio porque é consultada extensivamente durante o processo de entrega de itens da lista (cálculo de cubagem/m³ para logística, validação de "fora de linha") — ver uso em `ganlib3.prg:1010-1018` (cálculo de `nM3` para autorização de entrega de itens `LSTCASAM`).
**Prefixo de campos:** `H` (a maioria dos campos "atuais"); campos de valores fiscais "futuros/atualizados" usam prefixos como `N`, `E` (ex.: `NCLBC_AT`, `EBC_7`) — ver observações.
**Chave de consulta / índice principal:** `HCOD` (código do produto, índice 1) — mesma chave de `ECADMAT`/`MAT`.

### Campos (agrupados por categoria; tabela muito ampla — 100+ colunas observadas)

#### Identificação e cadastro
| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| HCOD | CHAR(14) | Código do produto (chave, índice 1) | `api-printer.prg:375`, `funcoesmastersaf.prg:2868` |
| HDESC / HDESCLONG | CHAR | Descrição curta / longa do produto | grep |
| HDATA | DATE | Data de abertura da ficha de homologação | `ean_correio.prg:149` |
| HUSER / EUSER | CHAR | Usuário que criou/alterou a ficha | grep |
| DT_CAD | DATE | Data de cadastro | grep |
| HATIVO | LOGICAL | Produto ativo | grep |
| STATUSITEM | CHAR | Status do item | grep |
| FORA_LINHA / MFLIN | LOGICAL | Produto fora de linha (campo espelhado de `ECADMAT->MFLIN`) | `ganlib3.prg:992` (uso conjunto `mat->mflin`) |
| HLINHA / LINHA | CHAR | Linha do produto | grep |
| HMARCA | CHAR | Marca do produto | grep |
| HFOR / HFORNEC / FORNEC | CHAR | Fornecedor | grep |
| HFORTP | CHAR | Tipo de fornecedor | grep |
| HGPROD / HGRPMERC | CHAR | Grupo de produto / grupo de mercadoria | grep |
| HCAT | CHAR | Categoria | grep |
| GRUPO_EXC | CHAR | Grupo de exceção | grep |
| SUBSTITUID | CHAR | Código do produto substituto (quando descontinuado) | grep [INFERÊNCIA] |
| HQWERTY | CHAR | [INFERÊNCIA — nome sem contexto localizado; possivelmente campo de teclado/atalho de cadastro] | grep |

#### Dimensões e logística
| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| HCUB | NUMBER | Cubagem (m³) — versão 1 | grep |
| HCUB2 | NUMBER | Cubagem (m³) — versão usada no cálculo de entrega de itens de Lista de Casamento (`nM3 += EFHPROD->HCub2 * Fcarp_CP->dQte`) | `ganlib3.prg:1015` |
| HPESO / HPESO2 | NUMBER | Peso do produto (duas variantes/unidades) | grep |
| HAREACM2 | NUMBER | Área em cm² | grep |
| HFORMATO | CHAR | Formato de embalagem | grep |
| HEMBL_COMP | CHAR/LOGICAL | Embalagem completa | grep |
| HEANCAIXA | CHAR | EAN da caixa (embalagem master) | grep |
| HUND_CP / HUND_VEN | CHAR | Unidade de compra / unidade de venda | grep |
| HLEADTIME | NUMBER | Lead time de reposição | grep |
| HPCTMIN | NUMBER | Percentual mínimo (estoque?) | grep [INFERÊNCIA] |
| HPORT_MIN | CHAR/LOGICAL | Porte mínimo | grep [INFERÊNCIA] |
| HTIPCAP | CHAR | Tipo de capacidade | grep [INFERÊNCIA] |

#### Dados fiscais
| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| HNCM / NCM | CHAR(8) | Código NCM | Consolidado `_consolidado_analises_legadas.md:6407` |
| HCEST | CHAR(7) | Código CEST | Consolidado `:6407` |
| HPOSFIS | CHAR | Posição fiscal | grep |
| HICM / ICMS | NUMBER(5,2) | Alíquota de ICMS | grep |
| HICMSTANT | NUMBER | ICMS antecipado | grep |
| HBC_ICM | NUMBER | Base de cálculo ICMS | grep |
| HMAL_ICM | NUMBER | [INFERÊNCIA — possivelmente "margem de agregação legal" ICMS-ST] | grep |
| ICMS_ST | NUMBER | ICMS Substituição Tributária | grep |
| MVA | NUMBER(7,2) | Margem de Valor Agregado (ICMS-ST) | grep |
| HIPI / IPI | NUMBER(5,2) | Alíquota de IPI | grep |
| HIPI_ALIMP | NUMBER | [INFERÊNCIA — IPI alíquota implícita/reduzida] | grep |
| HEX_TIPI / EX_TIPI | CHAR | Código EX-TIPI | grep |
| HPIS_CONF | CHAR | Configuração de PIS | grep |
| HCSTORIG | CHAR | CST de origem | grep |
| HORIG | CHAR(1) | Origem da mercadoria (tabela CST origem 0-8) | grep |
| HGRPEXCIBS | CHAR | Grupo de exceção IBS (Reforma Tributária) | grep |
| HCORRELET | CHAR/LOGICAL | Correlato eletrônico [INFERÊNCIA] | grep |
| Campos "AT" (atualizados/futuros): NCLBC_AT, NCLINTATNE, NCLINTATSU, NCLINTR_AT, NCLINTRAAT, NDT_VIGFIM, NEMPSULAT, NENTBC_AT, NFCPINTRAT, NFCPNE_AT, NFCPS_AT, NFCPSUL_AT, NIVAADICAT, NIVAAT, NMSG_AT, NNEAT | diversos | Conjunto de campos fiscais paralelos (ICMS interestadual, FCP, IVA) com sufixo "_AT", aparentemente representando **valores futuros/vigência posterior** de uma reforma tributária (nomes muito próximos aos campos "E" abaixo) — usados junto com `EDT_VIG`/`NDT_VIGFIM` (datas de vigência) | grep [INFERÊNCIA — estrutura sugere par "valor vigente" (E) vs "valor futuro" (N/AT), mas não há confirmação direta em comentário de código] |
| Campos "E" (vigentes): EBC_7, EBC_12, ECLINTER, ECLINTERSU, ECLINTRA, EDT_VIG, EEMPSUL, EICMS_RE, EICMSST_RE, EIVAADIC, ENE, ETP_FECP, EUF | diversos | Contrapartida "vigente" dos campos "AT" acima (base de cálculo 7%/12%, alíquotas interestaduais, ICMS-ST reduzido, FCP, UF de referência) | grep [INFERÊNCIA] |
| FECP | NUMBER | Fundo de Combate à Pobreza | grep |
| C_BENEF | CHAR | Código de benefício fiscal | grep |
| CARGA_EA | NUMBER | Carga tributária efetiva/aparente [INFERÊNCIA] | grep |
| RED_IVA_EA | NUMBER | Redução de IVA efetiva/aparente [INFERÊNCIA] | grep |
| HGRPEXCIBS / HGRPMERC | CHAR | Ver acima | — |
| DESCR_FORN | CHAR | Descrição do fornecedor | grep |
| EAN | CHAR(13/14) | Código EAN do produto (referência; ver também `ECADBAR`) | grep |
| BC | CHAR/NUMBER | Base de cálculo (genérico) [INFERÊNCIA] | grep |
| H3G / HCREMOTO / HCXMASTER / HCORES / HGARFABMES / HNAVWWW / HOSSDK / HVOLT / HWIFI | diversos | Atributos técnicos de ficha técnica (conectividade 3G, controle remoto, caixa master, cores, garantia do fabricante em meses, navegador/WWW, sistema operacional, voltagem, wifi) — campos de especificação técnica do produto, prováveis para e-commerce/ficha técnica | grep [INFERÊNCIA] |
| HDIASVALID / HTEMVALID | NUMBER/LOGICAL | Dias de validade / tem validade (produto perecível) | grep |
| HCARACT | CHAR | Características do produto | grep |
| HPRSUG / HMD_SUG | NUMBER | Preço sugerido / margem sugerida | grep |
| HPPB | CHAR/NUMBER | [INFERÊNCIA — usado em `!Empty(EFHPROD->HPPB)`, condição de elegibilidade, possivelmente "Processo Produtivo Básico" (Lei de Informática)] | `caixa_at.prg:4282`, `ganlib1.prg:25595,25610` |
| HCODEXC | CHAR | Código de exceção | grep |
| HTPCODBAR | CHAR | Tipo de código de barras | grep |
| HLOGULTALT | CHAR | Log da última alteração (usuário+data) | grep |
| HMONITOR | CHAR/LOGICAL | [INFERÊNCIA — flag de monitoramento do item] | grep |
| IDESC | CHAR | [INFERÊNCIA — descrição alternativa/idioma] | grep |

#### Garantia e seguro
| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| HCATGAR | CHAR | Categoria de garantia do produto (usada para determinar elegibilidade a serviços de garantia) | `extrai_cad.prg:772` |
| HCATSEG | CHAR | Categoria de seguro do produto | `extrai_cad.prg:787` |
| HGAR_FAB | NUMBER | Garantia de fábrica (meses) | grep |
| HGAR_OBS | CHAR | Observação sobre garantia | grep |

#### Workflow de aprovação da Ficha de Homologação
| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| HAP_C | CHAR | Login de quem aprovou pela **Diretoria Comercial** | `ean_correio.prg:140`; `ganlib6.prg:5296` |
| HAP_F | CHAR | Login de quem aprovou pela **Diretoria Financeira** | `ean_correio.prg:141`; `ganlib6.prg:5321` |
| HAP_CAD | CHAR | Login de quem aprovou pelo **Depto. de Cadastro** | `ean_correio.prg:142`; `ganlib6.prg:5310` |
| HAP_CON | CHAR | Login de quem aprovou pela **Contabilidade** (obrigatório apenas quando `lMpdoBem`) | `ganlib6.prg:5341,5351,5377` |
| HAP_V | CHAR | Login de aprovação de Vendas (gravado junto com `HAP_C`) | `ganlib6.prg:5298` |
| HAP_CC | CHAR | Marcador fixo `"gan"` gravado quando há aprovação comercial ou de vendas | `ganlib6.prg:5297,5370` |
| HAP_ISENTO | LOGICAL/CHAR | Flag de isenção de aprovação | grep |
| HLOGAP_C / HLOGAP_F / HLOGAP_CAD / HLOGAP_CON | CHAR | Texto "login,data" de cada aprovação (usado para exibição na ficha impressa) | `ganlib6.prg:6307-6313` |
| HDTAPROV / EAPROV | DATE | Data de aprovação da ficha | `cpmail.prg:2423` |
| HEMPSUL | CHAR/LOGICAL | [INFERÊNCIA — flag "empresa sul"?] | grep |

### Índices (ordens `DbSetOrder`)

| Ordem | Chave | Uso |
|---|---|---|
| 1 | `HCOD` (código do produto) | `api-printer.prg:375,403`; `api-product.prg:210-211`; `apura_cub_estoque.prg:79,133`; `funcoesmastersaf.prg:2868,2981`; `edi.prg:2518-2519`; `finddeliverydate.prg:995` |

### Relacionamentos
- HCOD → ECADMAT.MCOD — mesma chave de produto do cadastro de materiais
- HCATGAR / HCATSEG → tabelas de categoria de garantia/seguro (não documentadas neste domínio)
- Consultada por LSTCASAM (indiretamente, via `FCARP_CP->DCOD`) durante autorização de entrega (cálculo de cubagem, checagem "fora de linha")

### Rotinas .prg relevantes
- `ganlib3.prg` (linhas ~1010-1018) — cálculo de cubagem (`HCUB2`) para validar autorização de entrega de itens de Lista de Casamento.
- `ganlib6.prg` (linhas ~5268-5380, ~6300-6315) — workflow completo de aprovação multi-departamental da ficha de homologação (Comercial/Financeiro/Cadastro/Contábil).
- `ean_correio.prg` / `ean_coleta.prg` — validação: EAN só é liberado/coletado se a ficha (`EFHPROD`) tiver todas as aprovações (`HAP_C`, `HAP_F`, `HAP_CAD`); fichas abertas há mais de 30 dias sem aprovação completa são expurgadas.
- `cpmail.prg` / `cpmail_pe.prg` — envio de e-mails de cobrança/alerta sobre fichas pendentes de aprovação.
- `cad_mastersaf.prg` / `funcoesmastersaf.prg` — cadastro mestre de dados fiscais (SAF/tributário) do produto.
- `apura_cub_estoque.prg` / `checkcub.prg` — apuração de cubagem de estoque a partir de `HCUB`/`HCUB2`.

### Observações / Inferências assumidas
- `EFHPROD` é uma tabela **de escopo geral do catálogo de produtos** (não específica de Lista de Casamento); foi documentada aqui por estar explicitamente listada no escopo solicitado e por seu uso direto no fluxo de autorização de entrega de itens da lista.
- A tabela é extremamente larga (mais de 100 colunas observadas via grep). Dado o volume, os campos foram agrupados por categoria funcional (identificação, dimensões/logística, fiscal, garantia/seguro, workflow de aprovação) em vez de listados em ordem alfabética simples, para facilitar o entendimento por outra IA/desenvolvedor.
- Muitos campos fiscais têm nomes muito técnicos e pouco contexto de uso direto no código pesquisado (ex.: `NCLBC_AT`, `EBC_12`, `EIVAADIC`) — a hipótese de que representam "par vigente/futuro" de uma mudança de regra tributária (ICMS interestadual, FCP) é razoável dado o padrão de nomenclatura e a presença de campos de data de vigência (`EDT_VIG`, `NDT_VIGFIM`), mas **não foi confirmada** por comentário explícito no código-fonte pesquisado — marcados `[INFERÊNCIA]`.
- Não foi encontrado nenhum `DbSetOrder` diferente de 1 (`HCOD`) — é provável que a tabela tenha apenas este índice principal no uso observado, embora não se possa descartar a existência de outros índices Oracle não exercitados pelas rotinas grepadas.

---

## ECADBAR
**Propósito de negócio:** Cadastro de **códigos de barras (EAN)** vinculados a produtos — um produto pode ter mais de um código de barras (unidade, caixa master, código FastShop interno). É consultada extensivamente no PDV (para identificar o produto a partir do código escaneado) e em processos fiscais (impressão de NF-e/NFC-e/SAT, exigência de que o código de barras da nota confira com o cadastrado).
**Prefixo de campos:** `C`
**Chave de consulta / índice principal:** Índice 1 (default) = `CODBAR`/`CBARRA` (código de barras escaneado); Índice 2 = `CODGAN` (código do produto)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CODGAN | CHAR(14) | Não | Código do produto no sistema GAN, FK para `ECADMAT`/`MAT` (chave do índice 2) | `cadean.prg:112`; `caixa_lib.prg:21236,21330` (`retorna_ean(ecadbar->codgan)`) |
| CODBAR | CHAR(14) | Sim | Código de barras (EAN) "oficial"/gerado do produto — usado para impressão e conferência fiscal | `ajusta_nfe_tz.prg:527`; `caixa_ecf.prg:9561`; `caixa_lib.prg:19767,19805,21236` |
| CBARRA | CHAR(14) | Sim | Código de barras originalmente cadastrado/coletado (pode divergir de `CODBAR` — comparação usada para NFC-e/SAT: `if ecadbar->codbar <> ecadbar->cbarra`) | `caixa_ecf.prg:9561-9562`; `edi.prg:1708-1711`; `ext_ent_sai.prg:456,805,1258` |
| CODBARFS | CHAR | Sim | Código de barras interno FastShop (padrão próprio, distinto do EAN) | `caixa_lib.prg:21239,21264` |
| CCONJ | CHAR | Sim | Indicador/código de "conjunto" (kit de produtos vendidos sob um único código de barras) | `caixa_lib.prg:21241,21266` |
| CTIPO | CHAR | Sim | Tipo do código de barras | grep [INFERÊNCIA — sem contexto de uso rico localizado] |
| CVALID | LOGICAL | Sim | Flag indicando que o código de barras é válido/homologado. Controla se o valor pode ser usado em processos fiscais (`if ecadbar->cvalid .or. nI==2`) | `cadean.prg:112`; `cad_codbar.prg:57`; `ganlib2.prg:84393`; `ganlib3.prg:31300` (e dezenas de ocorrências similares) |
| CREETIQ | CHAR(1) | Sim | Flag de reimpressão de etiqueta (`"N"` observado como valor de comparação) | `ganlib1.prg:73947` |
| CUSER | CHAR | Sim | Usuário responsável pelo cadastro/validação do código de barras (logado em `ean_coleta.prg` via `FLogEanColeta`) | `ean_coleta.prg:637,693,752` |

### Índices (ordens `DbSetOrder`)

| Ordem | Chave | Uso |
|---|---|---|
| 1 (default) | `CODBAR`/`CBARRA` (código de barras escaneado) | `cad_codbar.prg:54` (`DbSeek(VPCOD)` sem `DbSetOrder` explícito — ordem default) |
| 2 | `CODGAN` (código do produto) | `ajusta_nfe_tz.prg:525-526`; `api-billing-printer.prg:96,115,127,146`; `caixa_ecf.prg:4321,4333,4349,4361,9560`; `caixa_lib.prg:19588,19621,19766,19804,21226,21320,29861,29888,30330,30357` |

### Relacionamentos
- CODGAN → ECADMAT.MCOD — produto ao qual o código de barras pertence
- Consultada por `LSTCASAM` indiretamente via `FCARP_CP->DCOD` no fluxo de PDV/entrega (impressão de cupom/nota com EAN correto)

### Rotinas .prg relevantes
- `cad_codbar.prg` — cadastro manual de código de barras.
- `cadean.prg` — validação de EAN coletado contra o cadastro (`CVALID`).
- `ean_coleta.prg` — coleta/atualização de EAN, com log de alterações (`CUSER`, `CVALID`).
- `caixa_ecf.prg` / `caixa_lib.prg` — uso em PDV/ECF/SAT: leitura do código de barras no checkout, impressão de EAN no cupom, geração de tag `<cBarra>` para SAT/NFC-e.
- `ss_gan_ext_ecadbar.prg` — extração/exportação de `ECADBAR` para integração externa.
- `edi.prg` / `edi_man.prg` — uso do EAN (`CBARRA`/`CODBAR`) em integração EDI.

### Observações / Inferências assumidas
- A diferença exata entre `CBARRA` e `CODBAR` não está documentada em nenhum comentário explícito, mas o uso em `caixa_ecf.prg:9561` (`if ecadbar->codbar <> ecadbar->cbarra`) confirma que são dois campos distintos e que o sistema compara ativamente os dois valores antes de decidir se envia a tag `<cBarra>` no SAT — sugerindo que `CBARRA` é o código "como coletado/origem" e `CODBAR` o código "oficial gerado pelo sistema" (via função `retorna_ean(codgan)`).
- `CTIPO` foi localizado apenas na listagem de campos únicos (`ALIAS->CAMPO`), sem uso em lógica de negócio nas ocorrências pesquisadas — mantido na estrutura por integridade, marcado `[INFERÊNCIA]`.

---

## VVTMP2 [TABELA TEMPORÁRIA]
**Propósito de negócio:** **Não é uma tabela persistente do domínio de Lista de Casamento.** É um DBF **temporário e efêmero**, criado em tempo de execução pelo comando Clipper `TOTAL ON <campo> TO vvtmp2` dentro das rotinas de **Relatório Gerencial** (`gan_89.prg`/`gerencial.prg`), a partir de uma base intermediária `vvtmp1` (que por sua vez é um recorte filtrado de `VMBASE`, a base de vendas usada nesses relatórios). Serve para agregar (somar) valores de venda/margem por tabela de negócio (`BTAB`) ou por linha de produto (`BLINHA`) dentro de uma janela de datas escolhida pelo usuário no relatório. **Confirmado como temporária**: é criada, lida e fechada (`close vvtmp2`) dentro do mesmo bloco de código, com nome de arquivo derivado de `RandNom()` (nome aleatório) + sufixos `"1"`/`"2"`, e nunca é referenciada fora de `gan_89.prg`.
**Prefixo de campos:** `B` (herdado da estrutura de `VMBASE`, já que `TOTAL ON` preserva a estrutura da tabela de origem, apenas somando os campos numéricos por grupo)
**Chave de consulta / índice principal:** Índice implícito por `BTAB` (ou `BLINHA`, conforme a variante do relatório) — criado via `INDEX ON btab TO &vvtmp1` antes do `TOTAL ON`.

### Campos
(estrutura herdada de `VMBASE`/`vvtmp1` — tabela de vendas usada no relatório gerencial; campos observados no uso pós-`TOTAL ON`)

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| BTAB | CHAR(2) | Não | Código da tabela de negócio (dimensão de agrupamento em uma variante do relatório) | `gan_89.prg:13977-13993` |
| BLINHA | CHAR(2) | Não | Código da linha de produto (dimensão de agrupamento na outra variante do relatório) | `gan_89.prg:14491-14498` |
| BDT | DATE | Sim | Data de referência do agrupamento (data do dia filtrado) | `gan_89.prg:13993` |
| BCOD | CHAR(14) | Sim | Código do produto (presente na base antes do `TOTAL`, usado para filtro `dele for myat(left(bcod,2),_servicos)>0`) | `gan_89.prg:13976` |
| BQTE | NUMBER | Sim | Quantidade somada | `gan_89.prg:13994` |
| BVRNF | NUMBER(13,2) | Sim | Valor de venda (NF) somado | `gan_89.prg:13994` |
| BVLIQ | NUMBER(13,2) | Sim | Valor líquido somado | `gan_89.prg:13995` |
| BCREP | NUMBER(13,2) | Sim | Valor de "representante"/repasse somado | `gan_89.prg:13995` |
| BADM / BLJP / BADD | NUMBER(13,2) | Sim | Componentes de "gastos gerais" (administrativo, lojista, adicional — somados em `tbgg3`) | `gan_89.prg:13996` |
| BCOMIS | NUMBER(13,2) | Sim | Comissão somada | `gan_89.prg:13997` |
| BFRETE | NUMBER(13,2) | Sim | Frete somado | `gan_89.prg:13997` |
| BREBATE | NUMBER(13,2) | Sim | Rebate somado | `gan_89.prg:13998` |
| BFOR_AV | NUMBER(13,2) | Sim | Valor "fornecedor à vista" somado [INFERÊNCIA] | `gan_89.prg:13998` |
| BENC_CP | NUMBER(13,2) | Sim | Encargo de compra somado | `gan_89.prg:13999` |
| BJUR | NUMBER(13,2) | Sim | Juros somados | `gan_89.prg:13999` |
| BMB1 / BMB2 | NUMBER(13,2) | Sim | Margem bruta 1/2 somada | `gan_89.prg:14000` |
| BSUG | NUMBER(13,2) | Sim | Valor sugerido somado | `gan_89.prg:14000` |
| BMG / BMG2 / BMG3 | NUMBER(13,2) | Sim | Margens (1/2/3) somadas — usadas na variante por `BLINHA` | `gan_89.prg:14500-14501` |
| BCAT | CHAR | Sim | Categoria (mantida na variante por linha) | `gan_89.prg:14501` |

### Relacionamentos
- Nenhum — tabela derivada/agregada em memória de disco temporário, sem FK persistente. Seus dados são copiados para `VVMTAB` (outra tabela temporária, criada via `COPY STRU TO`) e depois exibidos em tela; não há gravação em tabela definitiva.

### Rotinas .prg relevantes
- `gan_89.prg` (linhas ~13927-14200 e ~14460-14660) — rotina de Relatório Gerencial que cria `vvtmp1`/`vvtmp2` dinamicamente a partir de `VMBASE`, agrupando por `BTAB` ou `BLINHA`.
- `gerencial.prg` — apenas referencia a variável `vvtmp2` na declaração de variáveis locais (`Local vvtmp1,vvtmp2,arqx,_x`), sem lógica adicional relevante encontrada.

### Observações / Inferências assumidas
- **Confirmado como tabela temporária** conforme suspeita do escopo da tarefa: é criada com `TOTAL ON ... TO &vvtmp2`, aberta com `USE &vvtmp2 EXCLUSIVE ALIAS vvtmp2`, consumida e fechada com `CLOSE vvtmp2` dentro do mesmo trecho de código, sempre com nome de arquivo gerado dinamicamente (`RandNom()+"z"+"1"+"2"`). Não existe em nenhum ponto do código uma definição de estrutura fixa para "vvtmp2" — sua estrutura é 100% herdada da tabela de origem (`VMBASE`) no momento da cópia (`COPY STRU TO`) mais o efeito do `TOTAL ON` (soma numérica agrupada).
- Não pertence, em sentido estrito, ao domínio de Lista de Casamento — foi documentada aqui apenas por constar explicitamente no escopo solicitado.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    LSTCOBS ||--o{ LSTCASAM : "BCODLST = NCODLST (1 lista : N itens)"
    LSTCASAM ||--o{ LSTSTATUS : "gera evento de status de AF"
    LSTCOBS }o--|| SCADGER : "BNOIVO / BNOIVA -> RCOD"
    LSTCASAM }o--|| SCADGER : "NNOIVO / NNOIVA / NPRES -> RCOD"
    LSTCOBS }o--|| SCADCID : "BCIDET -> DCOD"
    LSTCASAM }o--|| ECADMAT : "NCOD -> MCOD"
    LSTCASAM }o--o| FCARPED : "NPED (+NFIL+NTAB) -> CPED"
    LSTCASAM }o--o| FRSAID : "NNF/NNFR4/NNFREM/NNFDV -> SNUMDOC (notas de venda/remessa/devolucao)"
    FRSERV }o--|| SCADGER : "GCLI -> RCOD"
    FRSERV }o--o| LSTCASAM : "GTAB='LC' + GCLI/GPED (servico vinculado a item da lista)"
    FRSERV ||--o{ FNFCONTR : "GCHAVESERV -> NCHAVESRV (1:N notas fiscais de servico)"
    EFHPROD ||--|| ECADMAT : "HCOD -> MCOD (1:1 ficha tecnica/fiscal do produto)"
    ECADBAR }o--|| ECADMAT : "CODGAN -> MCOD (N codigos de barras : 1 produto)"
    LSTCASAM }o..|| EFHPROD : "NCOD -> HCOD (consulta cubagem/HCUB2 na autorizacao de entrega)"
    LSTCASAM }o..|| ECADBAR : "NCOD -> CODGAN (consulta EAN para impressao/PDV)"

    LSTCOBS {
        NUMBER BCODLST PK
        CHAR BNOIVO FK
        CHAR BNOIVA FK
        DATE BDTC
        NUMBER BSITUACAO
        NUMBER BCIDET FK
        CHAR BFIL
    }
    LSTCASAM {
        NUMBER SR_RECNO PK
        NUMBER NCODLST FK
        CHAR NCOD FK
        NUMBER NSEQ
        NUMBER NPED FK
        CHAR NPRES FK
        CHAR NNOIVO FK
        CHAR NNOIVA FK
        NUMBER NPRECO
        NUMBER NNF
        NUMBER NAF
    }
    LSTSTATUS {
        NUMBER CODLISTA FK
        CHAR PRODUTO FK
        NUMBER SEQUENCIA
        CHAR STATUSAF
        CHAR ENVIADO
        DATE DATA
    }
    FRSERV {
        NUMBER GEMP
        CHAR GFIL
        NUMBER GCERT
        NUMBER GCHAVESERV PK
        CHAR GCLI FK
        CHAR GTAB
        CHAR GSERV
        NUMBER GVRSERV
    }
    EFHPROD {
        CHAR HCOD PK
        CHAR HNCM
        CHAR HCEST
        NUMBER HCUB2
        CHAR HAP_C
        CHAR HAP_F
        CHAR HAP_CAD
    }
    ECADBAR {
        CHAR CODGAN FK
        CHAR CODBAR
        CHAR CBARRA
        LOGICAL CVALID
    }
    VVTMP2 {
        CHAR BTAB "temporario, sem PK persistente"
        NUMBER BVRNF
        NUMBER BVLIQ
    }
```
