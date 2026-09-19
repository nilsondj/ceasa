# Módulo Financeiro — Contas a Receber, Carnê/Carteira e Pedidos

Sistema GAN (xHarbour/Harbour sobre Oracle, ex-DBF). Documento reconstruído por engenharia reversa do código-fonte
(`ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, `INSERT INTO`/`Replace`), pois não existe DDL centralizado.
Fonte primária consultada: `docs-claude/appendix/_consolidado_analises_legadas.md` (grep por tabela, citado onde aplicável).
Campos e chaves sem confirmação direta no código estão marcados `[INFERÊNCIA]`.

Tabelas cobertas: `TCREC`, `TCPG_VEN`, `TCTP`, `FCPGMULT`, `FCARPED`, `FCARP_CP`, `FCPED_AT`, `FCPED_CP`, `FCPED_CEL`,
`FCARP_UF`, `FCARP_CEL`, `FCARPPRES`, `FCARPPRESI`, `FCARPCKD`, `ECPG_CP`, `RETNFURA`.

---

## TCREC

**Propósito de negócio:** Títulos a receber do carnê/carteira de crédito ao cliente (contas a receber "loja").
Guarda tanto títulos normais gerados a partir de uma NF de venda/serviço (parcelas a receber) quanto **créditos**
(valor negativo em `RVAL`) originados de devoluções, trocas (módulo ORM/Lista de Casamento) e cancelamentos de PIX.
É a tabela central de baixa de caixa (`caixa.prg`, `caixa_lib.prg`) e de bloqueio/liberação financeira.

**Prefixo de campos:** `R`

**Chave de consulta / índice principal:**
- Ordem 1: `REMP(1)+RFIL(2)+RCLI` — consulta por cliente (créditos disponíveis)
- Ordem 3 (principal): `REMP(1)+RFIL(2)+RDOCNUM(6)+RSERIE(2)` — consulta por NF
- Ordem 4: `REMP+RFIL+RDTEMIS` `[INFERÊNCIA]` — usada em rotinas de conciliação por período (`rot_dir1.prg`)
- Ordem 5: `RCHAVESERV` — consulta por chave de serviço (garantia/seguro)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REMP | NUMBER(1) | Não | Código da empresa | `ganlib3.prg:74342` (INSERT INTO TCREC) |
| RFIL | VARCHAR2(2) | Não | Código da filial | `ganlib3.prg:74343` |
| RCLI | VARCHAR2(7) | Não | Código do cliente (SCADGER.RCOD) | `ganlib3.prg:74344`; ordem 1 |
| RDOCTIP | VARCHAR2(2) | Não | Sigla do tipo de documento/movimento (ex: VM, VF, DV, DF, MF...) | `ganlib3.prg:74345` |
| RDOCNUM | NUMBER(6) | Não | Número da NF de origem | `ganlib3.prg:74346`; ordem 3 |
| RSERIE | VARCHAR2(2) | Não | Série da NF | `ganlib3.prg:74347`; ordem 3 |
| RCPGTO | VARCHAR2(2) | Sim | Condição de pagamento (FK TCPG_VEN.VCOD) | `ganlib3.prg:74350` |
| RDTEMIS | DATE | Sim | Data de emissão da NF/título | `ganlib3.prg:74351` |
| RDTVENC | DATE | Sim | Data de vencimento da parcela | `ganlib3.prg:74352` |
| RVAL | NUMBER(13,2) [INFERÊNCIA precisão] | Sim | Valor da parcela; **negativo = crédito disponível** (devolução) | `ganlib3.prg:74353`; `rot_dir1.prg` |
| RVALPG | NUMBER(13,2) [INFERÊNCIA precisão] | Sim | Valor efetivamente pago/baixado | `ganlib3.prg:74354` |
| RUSER | VARCHAR2(10) | Sim | Usuário que gerou o título | `ganlib3.prg:74357` |
| RPED | NUMBER(7) | Sim | Número do pedido de origem (FK FCARPED.CPED) | `ganlib3.prg:74358` |
| RTAB | VARCHAR2(2) | Sim | Tabela/filial de tabela de preço (FK FCADTAB) | `ganlib3.prg:74359` |
| RBCO | NUMBER(1) | Sim | Indicador de baixa via banco/meio eletrônico (1 = sim) `[INFERÊNCIA]` | `ganlib3.prg:74360,74400` |
| RDOCBCO | VARCHAR2(20) [INFERÊNCIA tamanho] | Sim | Documento/identificador do banco (nº comprovante, "CANC.PIX") | `ganlib3.prg:74361,74401` |
| RPARC1 | VARCHAR2(2) | Sim | Número da parcela (ex: "01") | `ganlib3.prg:74364` |
| RPARC2 | VARCHAR2(2) | Sim | Total de parcelas do título | `ganlib3.prg:74365` |
| RBAIX | LOGICAL/NUMBER(1) | Sim | Indica se o título já foi baixado | `ganlib3.prg:74366`; `ganlib3.prg:8683-8691` |
| RDT_BX | DATE | Sim | Data da baixa | `ganlib3.prg:74367` |
| RUSERBX | VARCHAR2(10) | Sim | Usuário/status da baixa: `""`=disponível, `"FINANC."`=bloqueado financeiro, `"SISTEMA"`=baixado pelo sistema, `"COR_TP"`=baixado por correção | consolidado L.2326-2330; `ganlib3.prg:74368` |
| RINSTR | VARCHAR2(60) [INFERÊNCIA tamanho] | Sim | Instruções/observações livres (ex: "Mv.CX.", "CREDITO CANC/INUT PIX...") | `ganlib3.prg:74371`; `rot_dir1.prg:860` |
| RCHAVESERV | NUMBER(9) [INFERÊNCIA tamanho] | Sim | Chave do serviço vinculado (FK FRSERV.GCHAVESERV), 0 = sem serviço | `ganlib3.prg:74372`; ordem 5 |
| RENC_CP | NUMBER(13,2) [INFERÊNCIA precisão] | Sim | Encargo cobrado (juros/multa embutidos na parcela) | `ganlib3.prg:74373`; comentário `Gera_TcrecSrv` (cria_tcrec.prg) |
| RDTPGTO | DATE | Sim | Data do pagamento (preenchida na baixa) | `ganlib3.prg:74374` |
| RDESC | NUMBER(13,2) [INFERÊNCIA] | Sim | Desconto concedido na baixa | `caixa.prg`, `gan_5d.prg` |
| RJUR | NUMBER(13,2) [INFERÊNCIA] | Sim | Juros cobrados na baixa | `caixa.prg`, `gan_5d.prg` |
| RENC_PG | NUMBER(13,2) [INFERÊNCIA] | Sim | Encargo efetivamente pago | `caixa.prg`, `ganlib2.prg` |
| ROCORR | VARCHAR2(2) [INFERÊNCIA tamanho] | Sim | Código de ocorrência da baixa/liberação (ex: "YY" = baixa via site) | `ganlib3.prg:8683-8691` |
| RTRANSACAO | VARCHAR2(20) [INFERÊNCIA tamanho] | Sim | Identificador da transação eletrônica (TEF/cartão/PIX) | `ganlib3.prg:12418-12419` |
| RDOCORIG | VARCHAR2(2) [INFERÊNCIA tamanho] | Sim | Tipo de documento original quando diferente de RDOCTIP (rastreio de embutidos) | `ganlib3.prg:43087-43100` |
| SR_RECNO | NUMBER | Não | Rowid/surrogate da linha na versão Oracle (substitui RECNO() do DBF) | uso disseminado em `QueryH`/migração Oracle |

### Relacionamentos
- RCLI → SCADGER.RCOD — cliente titular do título/crédito
- RCPGTO → TCPG_VEN.VCOD — condição de pagamento
- RPED + RTAB (+REMP+RFIL) → FCARPED.CPED / FCARPED.CTAB — pedido de venda de origem
- REMP+RFIL+RDOCNUM+RSERIE → FRSAID (NF de saída) — nota fiscal que originou o título/crédito
- RCHAVESERV → FRSERV.GCHAVESERV — serviço (garantia estendida/seguro) vinculado ao título
- RTAB → FCADTAB — tabela de preço/filial de faturamento
- Créditos de devolução (RVAL < 0, RTAB="LC") integram-se ao módulo de Lista de Casamento/ORM (`FTROCAS_ORM`, ver `docs-claude/appendix` seção Trocas) através de RCLI/RDOCNUM/RSERIE

### Rotinas .prg relevantes
- `cria_tcrec.prg` — geração manual/rotina de título de serviço (contém a função comentada `Gera_TcrecSrv` com todos os campos)
- `caixa.prg` / `caixa_lib.prg` / `caixa_at.prg` — baixa de títulos no caixa (maior volume de uso, ~675-920 refs)
- `ganlib3.prg` (`ganlib3_new.prg`/`_old.prg`) — funções de geração de crédito (`CriaCredito_Cancelamento_PIX`), baixa e consulta em massa
- `ss_gan_menu_pendcx.prg` — telas de pendências de caixa/conciliação
- `monitorlc.prg` — apuração de créditos de Lista de Casamento (LC) disponíveis por cliente
- `rot_dir1.prg` — rotina batch de verificação de "quebra de caixa" (ordem 4, por data de emissão)
- `movcredito.prg`, `extratolc.prg` — extrato/movimentação de créditos
- `verif_assurant.prg`, `verif_mapfre.prg` — conciliação de seguradoras parceiras (ordem 3)

### Observações / Inferências assumidas
- Precisão numérica (13,2) para campos monetários é inferida por analogia com `ERENT` (documentada no consolidado com `NUMBER(13,2)` para todos os campos de valor); não há DDL confirmando TCREC especificamente.
- RBCO é tratado como flag numérico (valor `1`) em `CriaCredito_Cancelamento_PIX`; seu significado exato (tipo de baixa/banco) não está documentado em comentário — `[INFERÊNCIA]`.
- A tabela é migrada para Oracle (`IsTableOracle("tcrec")` presente em dezenas de rotinas); em ambiente legado ainda convive com acesso DBF direto (`sele tcrec`/`seek`).

---

## TCPG_VEN

**Propósito de negócio:** Cadastro de condições de pagamento de **venda** (carnê/parcelamento ao cliente). Define
quantidade de parcelas, intervalo em dias, se é parcela fixa/única, e flags de crédito/débito/cheque para uso no
caixa e na emissão fiscal (definição de `indPag` da NFe).

**Prefixo de campos:** `V`

**Chave de consulta / índice principal:** Ordem 1 = `VCOD` (código da condição, ex: "00", "ZZ")

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| VCOD | VARCHAR2(2) | Não | Código da condição de pagamento (chave) | `ERENT.TCPGTO` FK; `TCREC.RCPGTO` FK |
| VQUOT | NUMBER(2) [INFERÊNCIA] | Sim | Quantidade de parcelas (quotas) | consolidado L.7869: `Tcpg_ven->vquot<=1` |
| VDPGTO | NUMBER(3) [INFERÊNCIA] | Sim | Dias para o 1º vencimento | consolidado L.7869/7900: "Periodo desejado em dias" (ver ECPG_CP análogo) |
| VDIAQT | NUMBER(3) [INFERÊNCIA] | Sim | Intervalo em dias entre parcelas subsequentes | `cria_tcrec.prg` (comentado, `Gera_TcrecSrv`: `tcpg_ven->vdiaqt`) |
| VFIX | LOGICAL | Sim | .T. = parcela única/fixa | `cria_tcrec.prg` comentado: `tcpg_ven->vfix` |
| VDESC | VARCHAR2(40) [INFERÊNCIA] | Sim | Descrição da condição de pagamento | uso genérico em telas |
| VTIPO_CART | VARCHAR2(2) [INFERÊNCIA] | Sim | Tipo de cartão associado | nome de campo |
| VMPGTO | VARCHAR2(2) [INFERÊNCIA] | Sim | Meio de pagamento | nome de campo |
| VMEIOECF | VARCHAR2(2) [INFERÊNCIA] | Sim | Código do meio de pagamento para o ECF/SAT/NFC-e | nome de campo |
| VCC | LOGICAL [INFERÊNCIA] | Sim | Flag "cartão de crédito" | nome de campo |
| VCHEQUE | LOGICAL [INFERÊNCIA] | Sim | Flag "cheque" | nome de campo |
| VCREDITO | LOGICAL [INFERÊNCIA] | Sim | Flag "crédito" | nome de campo |
| VDEBITO | LOGICAL [INFERÊNCIA] | Sim | Flag "débito" | nome de campo |
| VCREDCONC | VARCHAR2 [INFERÊNCIA] | Sim | Condição de crédito concedido/conciliação | nome de campo |
| VBLOQUEADO | LOGICAL [INFERÊNCIA] | Sim | Condição bloqueada para uso | nome de campo |
| VCODSAP | VARCHAR2 [INFERÊNCIA] | Sim | Código equivalente no SAP (integração) | nome de campo |
| VTEM_TXDIF | LOGICAL [INFERÊNCIA] | Sim | Indica taxa diferenciada | nome de campo |
| VVLR_TXDIF | NUMBER [INFERÊNCIA] | Sim | Valor/percentual da taxa diferenciada | nome de campo |
| VLDXFIN | LOGICAL/VARCHAR2 [INFERÊNCIA] | Sim | Flag de uso financeiro (ex: liberação financeira) | nome de campo |

### Relacionamentos
- VCOD é referenciado por `TCREC.RCPGTO`, `ERENT.TCPGTO`, `FCARPED.CCPGTO`, `FRSAID.SCPGTO`
- Lógica de condição à vista/prazo (usada na NFe/NFCe `indPag`): `(VQUOT<=1 AND VDPGTO>1) OR VQUOT>1` → "a prazo"; `VCOD="ZZ"` → "outros" (pagamento múltiplo, ver `FCPGMULT`); caso contrário → "à vista" (consolidado L.7864-7876)

### Rotinas .prg relevantes
- `ganlib1.prg` — maior volume de uso (165 refs), cálculo de condições em vendas/orçamento
- `caixa_at.prg` — seleção da condição de pagamento no caixa
- `ganlib3.prg`/`ganlib4.prg` — geração de NFe (`Cabecalho_NFE_Servico`, definição de `indPag`)
- `cria_tcrec.prg` — geração de parcelas do carnê a partir da condição (rotina comentada `Gera_TcrecSrv`)
- `api-order.prg`, `api-billing-invoice.prg` — integração e-commerce (mapeamento `conditionId`/`conditionCode` → VCOD)

### Observações / Inferências assumidas
- A maioria dos campos além de VCOD/VQUOT/VDPGTO/VDIAQT/VFIX não possui comentário explícito no código analisado; a descrição é inferida apenas pelo nome do campo — marcados `[INFERÊNCIA]`.

---

## TCTP

**Propósito de negócio:** *(observação importante — ver "Observações" abaixo)* Pelo padrão de campos (`TPFOR`,
`TPVAL`, `TPVENC`, `TPBAIX`, `TPPROTES`, `TPCPGTO`, `TPBLOQ`) e pelo uso predominante em `relfretes.prg` (relatório
de fretes) e nas rotinas de fatura de transportadora, **TCTP é a tabela de Títulos a Pagar a Fornecedores/Transportadoras**
(contas a pagar), não um título a receber de cliente. Está documentada aqui pois foi explicitamente solicitada no
escopo deste domínio; seu uso real está mais próximo do módulo de Contas a Pagar/Fretes do que de Contas a Receber.

**Prefixo de campos:** `TP`

**Chave de consulta / índice principal:**
- Ordem 1 `[INFERÊNCIA]`: `TPEMP(1)+TPFIL(2)+TPFOR+TPDNUM(8)+TPSERIEFAT` (fornecedor + fatura)
- Ordem 3: `TPEMP(1)+TPFIL(2)+TPDNUM(9)` — consulta direta por número de fatura/documento

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TPEMP | NUMBER(1) | Não | Código da empresa | `gan_5d.prg:51480`, `ganlib2.prg:30006` |
| TPFIL | VARCHAR2(2) | Não | Código da filial | idem |
| TPFOR | VARCHAR2(6) [INFERÊNCIA tamanho] | Sim | Código do fornecedor/transportadora (SCADGER) | `relfretes.prg:73` (ordem 1) |
| TPDNUM | NUMBER(8-9) | Não | Número do documento/fatura | `relfretes.prg:73`; ordem 3 |
| TPSERIEFAT | VARCHAR2(2) [INFERÊNCIA] | Sim | Série da fatura | `relfretes.prg:81,105,120` |
| TPDTIP | VARCHAR2(2) [INFERÊNCIA] | Sim | Tipo de documento/movimento (código usado em `ECADMOV`) | `in86_gerabase.prg:4569` (comentado) |
| TPDDT | DATE [INFERÊNCIA] | Sim | Data do documento/lançamento | `relfretes.prg:81`; `in86_gerabase.prg:4554` |
| TPDTREG | DATE [INFERÊNCIA] | Sim | Data de registro | nome de campo |
| TPVENC | DATE [INFERÊNCIA] | Sim | Data de vencimento | nome de campo |
| TPVAL | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor do título | nome de campo |
| TPVALPG | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor pago | nome de campo |
| TPBAIX | LOGICAL [INFERÊNCIA] | Sim | Título baixado | nome de campo |
| TPDT_BX | DATE [INFERÊNCIA] | Sim | Data da baixa | nome de campo |
| TPUSERBX/TUSERBX | VARCHAR2(10) [INFERÊNCIA] | Sim | Usuário que baixou | nome de campo |
| TPBLOQ | LOGICAL [INFERÊNCIA] | Sim | Título bloqueado | nome de campo |
| TMPBLOQ | VARCHAR2 [INFERÊNCIA] | Sim | Motivo do bloqueio | nome de campo |
| TPPROTES | LOGICAL/DATE [INFERÊNCIA] | Sim | Indicador/data de protesto | nome de campo |
| TPJUR | NUMBER [INFERÊNCIA] | Sim | Juros | nome de campo |
| TPCDESC | NUMBER [INFERÊNCIA] | Sim | Desconto concedido | nome de campo |
| TPCPGTO | VARCHAR2(2) [INFERÊNCIA] | Sim | Condição de pagamento | nome de campo |
| TPCHEQ | VARCHAR2 [INFERÊNCIA] | Sim | Nº cheque, quando pago em cheque | nome de campo |
| TPCART | VARCHAR2 [INFERÊNCIA] | Sim | Cartão utilizado | nome de campo |
| TPBCO | VARCHAR2 [INFERÊNCIA] | Sim | Banco | nome de campo |
| TPDOCBC | VARCHAR2 [INFERÊNCIA] | Sim | Documento bancário | nome de campo |
| TPDINH | NUMBER [INFERÊNCIA] | Sim | Valor pago em dinheiro | nome de campo |
| TPDINT | NUMBER [INFERÊNCIA] | Sim | Documento interno | nome de campo |
| TPCX | VARCHAR2 [INFERÊNCIA] | Sim | Caixa de baixa | nome de campo |
| TPEXTRA | VARCHAR2 [INFERÊNCIA] | Sim | Campo extra/observação | nome de campo |
| TPPREP | VARCHAR2 [INFERÊNCIA] | Sim | Preposto/responsável | nome de campo |
| TPECT | VARCHAR2 [INFERÊNCIA] | Sim | Relacionado aos Correios (ECT) `[INFERÊNCIA]` | nome de campo |
| TPTMO | VARCHAR2 [INFERÊNCIA] | Sim | Campo não identificado | nome de campo |
| TPVMO | VARCHAR2 [INFERÊNCIA] | Sim | Campo não identificado | nome de campo |
| TPDTPG | DATE [INFERÊNCIA] | Sim | Data de pagamento | nome de campo |
| TPDT_PROR | DATE [INFERÊNCIA] | Sim | Data de prorrogação | nome de campo |
| TOBS | VARCHAR2 [INFERÊNCIA] | Sim | Observações | nome de campo |
| TBORDERO | VARCHAR2 [INFERÊNCIA] | Sim | Número da borderô (remessa/pagamento) | nome de campo |
| TCHAVESAP | VARCHAR2 [INFERÊNCIA] | Sim | Chave de integração SAP | nome de campo |
| TFIL_DEV | VARCHAR2 [INFERÊNCIA] | Sim | Filial de devolução | nome de campo |
| TNF_DEP / TNFDEV / TNF_REM | NUMBER [INFERÊNCIA] | Sim | Números de NF relacionadas (depósito/devolução/remessa) | nome de campo |
| TNRFOR | VARCHAR2 [INFERÊNCIA] | Sim | Número do documento do fornecedor | nome de campo |
| TVRNFDEV | NUMBER [INFERÊNCIA] | Sim | Valor da NF de devolução | nome de campo |
| TXV_BCO / TXV_PED | VARCHAR2/NUMBER [INFERÊNCIA] | Sim | Referências cruzadas banco/pedido | nome de campo |
| TSERIE | VARCHAR2(2) [INFERÊNCIA] | Sim | Série do documento | nome de campo |
| SR_RECNO | NUMBER | Não | Rowid Oracle | migração Oracle |

### Relacionamentos
- TPFOR → SCADGER.RCOD (fornecedor/transportadora)
- TPEMP+TPFIL+TPDNUM+TPSERIEFAT → FRETES/CONHEC (frete/conhecimento de transporte, ver `relfretes.prg`, `grava_serie_fatura_frete.prg`)
- TPDTIP → ECADMOV (tipo de movimento contábil)

### Rotinas .prg relevantes
- `gan_5d.prg` — maior volume de uso (413 refs)
- `in86_gerabase.prg` — geração de base para integração fiscal (QIF)
- `relfretes.prg`, `grava_serie_fatura_frete.prg` — faturamento de frete/transportadora
- `cpmail.prg`, `cpmail2.prg` — envio de comunicação sobre títulos (e-mail)
- `atual_tcf.prg`, `canc_dev.prg` — atualização/cancelamento de títulos

### Observações / Inferências assumidas
- **Atenção:** apesar de listada no domínio "Contas a Receber", a evidência de código indica que TCTP é **Contas a Pagar** (prefixo `TP` = "Título a Pagar"). Documentado conforme solicitado, mas recomenda-se validar com o time de negócio antes de qualquer reescrita que assuma TCTP como recebível.
- A grande maioria dos campos não possui comentário no código-fonte disponível; descrições são inferidas exclusivamente pelo nome do campo e pelo contexto de uso em `relfretes.prg`/`in86_gerabase.prg`. Recomenda-se validação adicional antes de uso em reescrita de sistema.

---

## FCPGMULT

**Propósito de negócio:** Detalhe de **pagamento múltiplo** de um pedido (condição de pagamento `CCPGTO="ZZ"` em
`FCARPED`/`SCPGTO="ZZ"` em `FRSAID`), permitindo dividir o valor do pedido/nota em até 4 formas de pagamento
diferentes (cartão + dinheiro + crédito de troca, etc.).

**Prefixo de campos:** `P`

**Chave de consulta / índice principal:** Ordem 1 = `PEMP(1)+PFIL(2)+PPED(7)+PTAB(2)` (por pedido); em `caixa.prg`/`caixa_ecf.prg` a chave é complementada com `PNF`/número do documento fiscal quando a baixa é por NF.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PEMP | NUMBER(1) | Não | Código da empresa | ordem 1 |
| PFIL | VARCHAR2(2) | Não | Código da filial | ordem 1 |
| PPED | NUMBER(7) | Não | Número do pedido (FK FCARPED.CPED) | ordem 1 |
| PTAB | VARCHAR2(2) | Não | Tabela/filial de tabela (FK FCARPED.CTAB) | ordem 1 |
| PNF | NUMBER(6) [INFERÊNCIA] | Sim | Número da NF quando vinculado à baixa de caixa | `caixa.prg:9162` |
| PSERIE | VARCHAR2(2) [INFERÊNCIA] | Sim | Série da NF | nome de campo |
| PPLANO | VARCHAR2 [INFERÊNCIA] | Sim | Plano de pagamento (parcelamento cartão) | nome de campo |
| PCPG / PCPG1..PCPG4 | VARCHAR2(2) | Sim | Código da condição de pagamento de cada forma (até 4 formas, FK TCPG_VEN.VCOD) | padrão de campos `PCPG1..4` |
| PVR / PVR1..PVR4 | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor de cada forma de pagamento (até 4 formas) | padrão de campos `PVR1..4` |

### Relacionamentos
- PEMP+PFIL+PPED+PTAB → FCARPED (pedido)
- PCPG1..PCPG4 → TCPG_VEN.VCOD (cada forma de pagamento)
- Consultado na baixa de caixa (`caixa.prg`, `caixa_ecf.prg`) para reconstituir o detalhamento de formas de pagamento de uma venda `ZZ` (múltipla)

### Rotinas .prg relevantes
- `pr_ped.prg` — maior volume de uso (117 refs), pedido/orçamento
- `caixa_lib.prg` / `caixa.prg` / `caixa_ecf.prg` — baixa/consulta de pagamento múltiplo no caixa
- `api-order.prg`, `api-billing-invoice.prg`, `api-order-admin.prg` — integração e-commerce (grava condição `ZZ` com múltiplas formas)
- `ganlib4.prg` — funções auxiliares de geração de NF a partir do pagamento múltiplo

### Observações / Inferências assumidas
- O número exato de "slots" de forma de pagamento (1 a 4, campos `PCPG1..PCPG4`/`PVR1..PVR4`) foi inferido pela lista de campos únicos encontrados via grep; não foi confirmado limite superior (pode haver mais que 4 na versão atual).

---

## FCARPED

**Propósito de negócio:** **Cabeçalho do pedido de venda** — tabela central de todo o ciclo de vendas do GAN (loja,
televendas, e-commerce/VTEX, Click & Collect, Cross Docking, Lista de Casamento). Um registro por pedido; concentra
dados de cliente, vendedor, condição comercial, entrega/expedição, tributação (DIFAL/FCP) e integrações externas
(SAP, VTEX, TerraInHD). É referenciada por praticamente todo o restante do domínio financeiro/pedidos.

**Prefixo de campos:** `C`

**Chave de consulta / índice principal:** Ordem 1 = `CEMP(1)+CFIL(2)+CPED(7)+CTAB(2)`

### Campos
*(campos confirmados por uso direto no código; lista não exaustiva de ~100 campos identificados — agrupados por função de negócio)*

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CEMP | NUMBER(1) | Não | Código da empresa | `loja.prg:14400`; ordem 1 |
| CFIL | VARCHAR2(2) | Não | Filial onde o pedido foi realizado | `loja.prg:14401`; ordem 1 |
| CPED | NUMBER(7) | Não | Número do pedido (sequencial) | `loja.prg:14402`; ordem 1 |
| CTAB | VARCHAR2(2) | Não | Tabela de preço/tipo de pedido (ex: "LC"=Lista Casamento) | `loja.prg:14403`; ordem 1 |
| CFILIAL | VARCHAR2(2) | Sim | Filial de atendimento/estoque (pode diferir de CFIL) | `loja.prg:14413` |
| CPDT | DATE | Sim | Data do pedido | `loja.prg:14404` |
| CHORPED | VARCHAR2(8) | Sim | Hora do pedido (HH:MM:SS) | `loja.prg:14410` |
| CDTPRIOR | DATE | Sim | Data de prioridade (ordenação de atendimento/fila) | `loja.prg:14405` |
| CPRIOR | NUMBER [INFERÊNCIA] | Sim | Nível de prioridade do pedido | `ganlib5.prg:cprior = 0` |
| CDTASSEM | DATE | Sim | Data associada a montagem/"assemelhado" `[INFERÊNCIA]` | `loja.prg:14406` |
| CCODMOV | VARCHAR2(2) | Sim | Código do movimento (ex: "VM"=venda mercadoria, "W1"=Fast Incentivo) | `loja.prg:14407`; `ganlib4.prg` |
| CCPGTO | VARCHAR2(2) | Sim | Condição de pagamento (FK TCPG_VEN.VCOD; "ZZ"=múltiplo/FK FCPGMULT; "BO"=boleto) | `loja.prg:14408`; `caixa.prg` |
| CUSER | VARCHAR2(10) | Sim | Usuário que criou o pedido | `loja.prg:14409` |
| CRETIRA | VARCHAR2(40) [INFERÊNCIA] | Sim | Instrução/local de retirada ("RETIRA P/ CLIENTE") | `loja.prg:14411`; `gan_23f.prg:50116` |
| CCODCLI | VARCHAR2(7) | Sim | Código do cliente comprador (FK SCADGER.RCOD) | `loja.prg:14412` |
| CNOM | VARCHAR2(60) [INFERÊNCIA] | Sim | Nome do cliente (denormalizado) | `loja.prg:14415` |
| CCVEND | VARCHAR2 [INFERÊNCIA] | Sim | Código do vendedor | `loja.prg:14414`; `ganlib2.prg:66321` (seek em cadastro de vendedores) |
| CCODTABOR | VARCHAR2(2) | Sim | Código da "tabela origem"/canal (ex: "CC"=Click & Collect, "92"/"71"/"58"/"PS") | `loja.prg:14416`; `despack.prg` |
| CPRES | VARCHAR2(7) [INFERÊNCIA] | Sim | Código do cliente "presenteado" (Lista de Casamento) | `loja.prg:14417,14392`; FK SCADGER |
| CVRTOT | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor total do pedido | `gan_23f.prg:50111` |
| CVRFRET | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor do frete | `gan_23f.prg:50117` |
| CVRFRETCTB | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor de frete contábil | nome de campo |
| CENC_CP | NUMBER(13,2) [INFERÊNCIA] | Sim | Encargo cobrado no pedido | `gan_23f.prg:50118` |
| CFRET | VARCHAR2 [INFERÊNCIA] | Sim | Tipo/condição de frete | nome de campo |
| CUSTOFRETE | NUMBER(13,2) [INFERÊNCIA] | Sim | Custo do frete | nome de campo |
| CNOP | VARCHAR2(4) [INFERÊNCIA] | Sim | Natureza de operação (FK SNOP) | `gan_23f.prg:50115` |
| CHISTP | VARCHAR2(2) [INFERÊNCIA] | Sim | Histórico/status do pedido | `gan_23f.prg:50114` |
| CROSS_SHP | VARCHAR2(1) | Sim | "S"/"N" — pedido atendido via Cross Docking | `ganlib2.prg`, `cor_fcarp_uf.prg` |
| CCODTABOR / IDSHIPPING | VARCHAR2 | Sim | Identificador de shipping (Click & Collect / Cross Docking) | `caixa_lib.prg` |
| TRSP_CROSS | VARCHAR2 [INFERÊNCIA] | Sim | Transportadora do Cross Docking | `libintegra.prg` |
| DTPREVCOL | DATE | Sim | Data prevista de coleta (Cross Docking) | `libintegra.prg` |
| DTPREVTRAN | DATE | Sim | Data prevista de transferência/entrega TS/TZ | `ganlib5.prg`, `libintegra.prg` |
| DATACORTE | DATE | Sim | Data de corte para expedição | `libintegra.prg` |
| HORACORTE | VARCHAR2(8) [INFERÊNCIA] | Sim | Hora de corte para expedição | `libintegra.prg` |
| CSISORIG | VARCHAR2 [INFERÊNCIA] | Sim | Sistema de origem do pedido (integração) | `libintegra.prg`: `terrainhd->SISORIGEM` |
| CTIPOATEND | VARCHAR2(3) [INFERÊNCIA] | Sim | Tipo de atendimento (ex: "BLA"=chat) | `libintegra.prg`; `api-order.prg` |
| CTIPOVENDA | VARCHAR2 [INFERÊNCIA] | Sim | Tipo de venda (saleType da integração) | `libintegra.prg`; `api-order.prg:1924` |
| FIL_OPLOG | VARCHAR2(2) [INFERÊNCIA] | Sim | Filial do operador logístico terceirizado | `loja.prg:14395` (DMND0001872) |
| FIL_CROSS | VARCHAR2(2) [INFERÊNCIA] | Sim | Filial de origem do Cross Docking | nome de campo |
| CUSRCONFPG | VARCHAR2(20) [INFERÊNCIA] | Sim | Origem/usuário de confirmação de pagamento (ex: "TEFSITE","DEVSITE") | `caixa_lib.prg` |
| CUSERCRED | VARCHAR2(10) [INFERÊNCIA] | Sim | Usuário que liberou o crédito no pedido (condição BO) | `libintegra.prg` |
| CLIFETIME | NUMBER [INFERÊNCIA] | Sim | Indicador de "lifetime" do cliente (uso em regra de boleto) | `caixa.prg` |
| CLCRED | VARCHAR2/LOGICAL [INFERÊNCIA] | Sim | Flag de crédito liberado | nome de campo |
| CCONFCPGTO | VARCHAR2 [INFERÊNCIA] | Sim | Confirmação de condição de pagamento | `caixa.prg` |
| CAXBENEF | VARCHAR2(1) | Sim | "S"/"N" — pedido com benefício Fast Prime | `ganlib1.prg`: "verificar se eh pedido com beneficio" |
| CALIENAD | VARCHAR2 [INFERÊNCIA] | Sim | Indicador de alienação (financiamento) | nome de campo |
| CAPPLEDEP | VARCHAR2 [INFERÊNCIA] | Sim | Depósito/flag relacionado a produto Apple `[INFERÊNCIA]` | nome de campo |
| CAUTNOFRET | VARCHAR2 [INFERÊNCIA] | Sim | Autorização "no frete" `[INFERÊNCIA]` | nome de campo |
| CBONUS_APR | VARCHAR2(9) | Sim | Marca de refaturamento/bônus aprovado | `ganlib4.prg`: `SPACE(8)+"R"` |
| CCF | VARCHAR2 [INFERÊNCIA] | Sim | Contra-fatura / código fiscal `[INFERÊNCIA]` | nome de campo |
| CCODCOMISS / CNOMCOMISS | VARCHAR2 [INFERÊNCIA] | Sim | Código/nome do vendedor de comissão | nome de campo |
| CCOLETA | VARCHAR2/DATE [INFERÊNCIA] | Sim | Dados de coleta (Cross Docking/troca) | nome de campo |
| CCONTRAT | VARCHAR2 [INFERÊNCIA] | Sim | Número de contrato vinculado | `ganlib5.prg`: `!EMPTY(fcarped->ccontrat)` |
| CCOTA / CGRUP | VARCHAR2 [INFERÊNCIA] | Sim | Cota/grupo do pedido (parcelamento de itens por remessa — ver FCARP_CP) | `ganlib5.prg` |
| CDIASENT | NUMBER [INFERÊNCIA] | Sim | Dias para entrega | nome de campo |
| CDOCRET | VARCHAR2 [INFERÊNCIA] | Sim | Documento de retirada | nome de campo |
| CDTACORD | DATE [INFERÊNCIA] | Sim | Data de acordo comercial | nome de campo |
| CDTVIGINI / CDTVIGFIM / CHRVIGINI / CHRVIGFIM | DATE/VARCHAR2 [INFERÊNCIA] | Sim | Vigência (início/fim, data/hora) de alguma condição comercial | nome de campo |
| CDTBASE | DATE [INFERÊNCIA] | Sim | Data base de cálculo | nome de campo |
| CENTREGAFL | VARCHAR2 [INFERÊNCIA] | Sim | Entrega em filial `[INFERÊNCIA]` | nome de campo |
| CFORCA | VARCHAR2 [INFERÊNCIA] | Sim | Indicador de "força" de pack/atendimento | nome de campo |
| CFTEMBUT | VARCHAR2 [INFERÊNCIA] | Sim | Frete embutido | análogo a `FCARP_CP.DFTEMBUT` |
| CGCIDRES | NUMBER [INFERÊNCIA] | Sim | Código de cidade de residência do cliente | nome de campo |
| CGERPACK | VARCHAR2 [INFERÊNCIA] | Sim | Flag de geração de pack | nome de campo |
| CMULTREM | VARCHAR2 [INFERÊNCIA] | Sim | Pedido com múltiplas remessas | nome de campo |
| CVRSEG / CVRTRIBUT / CTRIBNCM / CPG_DIFAL / CPG_VRST / VRDIFAL / FCP_DIFAL / BCST_RV / VRST_RV | NUMBER [INFERÊNCIA] | Sim | Campos tributários (seguro, tributos, NCM, DIFAL, FCP, substituição tributária) do total do pedido | nomes de campo, análogos a `FCARP_CP` |
| ID_ETIQUET / IDSHIPPING / IDPERIODO | VARCHAR2 [INFERÊNCIA] | Sim | Identificadores de etiqueta/expedição/período de entrega (integração logística) | nomes de campo |
| DESCTPENTR / TIPCORREIO | VARCHAR2 [INFERÊNCIA] | Sim | Descrição do tipo de entrega / indicador de envio via Correios | nomes de campo |
| PROD_USADO | VARCHAR2/LOGICAL [INFERÊNCIA] | Sim | Indicador de produto usado (troca/seminovo) | nome de campo |
| RFSH_TOKEN | VARCHAR2 [INFERÊNCIA] | Sim | Token de integração (refresh token de API) | nome de campo |
| COBS | VARCHAR2(memo?) [INFERÊNCIA] | Sim | Observações do pedido | nome de campo |
| SR_RECNO | NUMBER | Não | Rowid Oracle | migração Oracle |

*(demais campos do grep — `ccontrat`, `cpvee`, `cseq`, `cseq_cad`, `ctel_ura`, `ctelcomiss`, `ctirarel`, `cttrans`,
`cvezes`, `cvrbonus`, `dtprevcol`, `dtprevtran`, etc. — existem confirmadamente na tabela mas não possuem comentário
de negócio localizado; tratar como `[INFERÊNCIA]` pelo nome até validação com o time funcional.)*

### Relacionamentos
- CCODCLI → SCADGER.RCOD — cliente
- CPRES → SCADGER.RCOD — cliente "presenteado" (Lista de Casamento)
- CCPGTO → TCPG_VEN.VCOD — condição de pagamento; se `"ZZ"` → detalhado em FCPGMULT (PEMP+PFIL+PPED+PTAB)
- CEMP+CFIL+CPED+CTAB → FCARP_CP.DEMP/DFIL/DPED/DTAB — itens do pedido (1:N)
- CEMP+CFIL+CPED+CTAB → FCARPPRES.PEMP/PFIL/PPED/PTAB — previsão de entrega do pedido (1:1)
- CEMP+CFIL+CPED+CTAB → FCARP_UF — alocação de itens por unidade de atendimento/Cross Docking (1:N via FCARP_CP)
- CEMP+CFIL+CPED+CTAB → TCREC.RPED/RTAB — títulos a receber gerados a partir do pedido
- Quando o pedido é totalmente atendido, um espelho do cabeçalho é gravado em **FCPED_AT** (mesma estrutura de chave/campos `C*`), via função `_copyreg("fcped_at","fcarped",.f.)` (`gan_23f.prg:50120`)
- CNOP → SNOP (natureza de operação)
- CTAB → FCADTAB (tabela de preço da filial)

### Rotinas .prg relevantes
- `loja.prg` — criação de pedido no balcão/loja (1570 refs, maior volume)
- `ganlib2.prg` — funções centrais de manipulação de pedido (1604 refs)
- `ganlib1.prg`, `ganlib3.prg`/`_new`/`_old` — regras fiscais, Cross Docking, Click & Collect
- `caixa.prg`/`caixa_lib.prg` — baixa/fechamento do pedido no caixa
- `gan_23f.prg` — atendimento/faturamento do pedido (geração de FCPED_AT/FCPED_CP e TCREC de serviços)
- `api-order.prg`, `api-order-admin.prg`, `api-billing-invoice.prg` — integração e-commerce (VTEX/marketplace)
- `libintegra.prg` — integração com TerraInHD (Cross Docking/TS/TZ)

### Observações / Inferências assumidas
- FCARPED tem ~100 campos identificados via grep; muitos são específicos de projetos pontuais (Fast Prime, Cross
  Docking, Click & Collect, Lista de Casamento) adicionados ao longo do tempo — não há garantia de que todos estejam
  em uso ativo hoje.
- Tamanhos de VARCHAR2 não confirmados por DDL foram estimados por uso observado (ex.: `SPACE(n)` em atribuições) ou
  deixados genéricos; todos marcados `[INFERÊNCIA]` quando aplicável.

---

## FCARP_CP

**Propósito de negócio:** **Itens do pedido de venda** (1:N com FCARPED). Um registro por item/SKU do pedido,
contendo quantidade pedida/atendida/reservada, tributação por item (ICMS/IPI/PIS/COFINS/DIFAL/ST), dados logísticos
(rua/box de separação, pack, conhecimento de transporte, placa do veículo) e vínculos com conjuntos (kits).

**Prefixo de campos:** `D`

**Chave de consulta / índice principal:** Ordem 1 = `DEMP(1)+DFIL(2)+DPED(7)+DTAB(2)` (múltiplos registros por
pedido — navegação sequencial com `DbSkip`); unicidade de item obtida acrescentando `DFILGQ+DCOD` (ou
`DCOD+DFILGQ` conforme rotina) à chave.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DEMP | NUMBER(1) | Não | Código da empresa | ordem 1; `bi_carga_lancamentos.prg` |
| DFIL | VARCHAR2(2) | Não | Filial do pedido | ordem 1 |
| DPED | NUMBER(7) | Não | Número do pedido (FK FCARPED.CPED) | ordem 1 |
| DTAB | VARCHAR2(2) | Não | Tabela/tipo do pedido (FK FCARPED.CTAB) | ordem 1 |
| DCOD | VARCHAR2(14) | Não | Código do produto (FK ECADMAT/MAT) | `ganlib1.prg` (`mat->(dbseek(...))`) |
| DFILGQ | VARCHAR2(2) [INFERÊNCIA] | Sim | Filial do CD/estoque que atenderá o item (Filial "GQ") | `altdtacord.prg`, `forcapack.prg` |
| DQTE | NUMBER(7,2) [INFERÊNCIA precisão] | Sim | Quantidade pedida do item | `caixa.prg`; `ganlib1.prg` |
| DQTE_AT | NUMBER(7,2) [INFERÊNCIA] | Sim | Quantidade atendida | `gan_23f.prg:50132`: `dqte_at with dqte` na criação |
| DQTE_RES | NUMBER(7,2) [INFERÊNCIA] | Sim | Quantidade reservada em estoque | `ganlib1.prg` (loc_reg) |
| DQTEVEN | NUMBER(7,2) [INFERÊNCIA] | Sim | Quantidade vendida/faturada `[INFERÊNCIA]` | `ganlib1.prg` |
| DQTE2REM | NUMBER(7,2) [INFERÊNCIA] | Sim | Quantidade a remeter `[INFERÊNCIA]` | `ganlib1.prg` |
| RSQTE | NUMBER [INFERÊNCIA] | Sim | Quantidade (residual?) usada em rotinas de ressuprimento `[INFERÊNCIA]` | nome de campo |
| DUNIT | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor unitário do item | `ganlib1.prg` |
| DDTENTR | DATE | Sim | Data de entrada/atendimento do item | nome de campo |
| DDTNF | DATE | Sim | Data da NF de faturamento do item | nome de campo |
| DDTPGTO | DATE | Sim | Data de pagamento | nome de campo |
| DDTSAI | DATE | Sim | Data de saída | nome de campo |
| DNF | NUMBER(6) | Sim | Número da NF que faturou o item | `ganlib1.prg:fcarp_cp->dnf==intNFVF` |
| DNFDV | NUMBER(6) [INFERÊNCIA] | Sim | Número da NF de devolução vinculada | nome de campo |
| DSERIE | VARCHAR2(2) [INFERÊNCIA] | Sim | Série da NF | nome de campo |
| DCANCEL | LOGICAL [INFERÊNCIA] | Sim | Item cancelado | nome de campo |
| DEMIT | DATE [INFERÊNCIA] | Sim | Data de emissão | nome de campo |
| DENC_CP | NUMBER(13,2) [INFERÊNCIA] | Sim | Encargo cobrado no item | análogo a `TCREC.RENC_CP` |
| DAL_ICM | NUMBER(5,2) | Sim | Alíquota de ICMS aplicada ao item | `ganlib1.prg`: "Zera a base de calculo caso nao possuir aliquota de ICMS" |
| DCALICM | NUMBER(13,2) [INFERÊNCIA] | Sim | Base/valor de cálculo do ICMS | nome de campo, contexto "base calculo do icm" |
| DAL_IPI | NUMBER(5,2) | Sim | Alíquota de IPI aplicada ao item | `ganlib1.prg`: `(fcarp_cp->dal_ipi/100))*fcarp_cp->dqte` |
| DBCIPI_IMP | NUMBER(13,2) [INFERÊNCIA] | Sim | Base de cálculo do IPI de importação | nome de campo |
| DALIPI_IMP | NUMBER(5,2) [INFERÊNCIA] | Sim | Alíquota de IPI de importação | nome de campo |
| DVLIPI_IMP | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor do IPI de importação | nome de campo |
| DREDPIS / DREDCOFINS | NUMBER [INFERÊNCIA] | Sim | Redução de base PIS/COFINS | nome de campo, "Classificacao Tributaria do PIS/COFINS" |
| ALIQ_DIFAL / VRDIFAL / FCP_DIFAL | NUMBER [INFERÊNCIA] | Sim | Alíquota/valor DIFAL e FCP (diferencial de alíquota interestadual) | nomes de campo |
| ALST_RV / BCST_RV / VRST_RV / REDBCST_RV / NMARGST_RV | NUMBER [INFERÊNCIA] | Sim | Alíquota/base/valor/margem de ICMS-ST (substituição tributária) | nomes de campo |
| DAT_DESC / DTX_DESC | NUMBER/DATE [INFERÊNCIA] | Sim | Data e percentual/taxa de desconto do item | `api-order.prg`: `DTX_DESC := discount.percent/100` |
| DCOMIS_C / DCOMIS_V | NUMBER [INFERÊNCIA] | Sim | Comissão de compra/venda do item | nomes de campo |
| DCODORIG | VARCHAR2(14) | Sim | Código do produto original (antes de substituição/expansão de kit) | `ganlib1.prg`: `mat->(dbseek(fcarp_cp->dcodorig))` |
| DCODTRANS | VARCHAR2(14) | Sim | Código do "conjunto"/kit ao qual o item pertence | `ganlib1.prg`: "Item do Conjunto" |
| DCONHEC | VARCHAR2(4) | Sim | Marca "CONJ" quando o item é parte de um conjunto/kit | `caixa.prg`: `dconhec = "CONJ"` |
| DCODCAMP | VARCHAR2 [INFERÊNCIA] | Sim | Código de campanha promocional | nome de campo |
| DEDI | LOGICAL | Sim | Indica se o item usou EDI (pedido eletrônico) | `ediimp.prg`: "item do pedido usou EDI" |
| DFTEMBUT | NUMBER(13,2) [INFERÊNCIA] | Sim | Frete embutido no valor do item | `ganlib1.prg` |
| DDESPSRV | NUMBER(13,2) | Sim | Despesa de serviço embutida (base para cálculo de IPI/ICMS) | `ganlib1.prg:` "Bruno Pereira - Projeto SAT e NFC-e" |
| DVRFRETE | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor do frete do item | nome de campo |
| DVRFRETCTB | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor de frete contábil do item | nome de campo |
| DVRSERV | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor de serviço vinculado ao item | nome de campo |
| DMERC_OR | VARCHAR2 [INFERÊNCIA] | Sim | Origem da mercadoria (comparado a `mat->morig`) | `ganlib1.prg` |
| DM1 | VARCHAR2/LOGICAL [INFERÊNCIA] | Sim | Flag "Projeto M1" (modernização caixa/PDV) | `caixa.prg`, `caixa_lib.prg` |
| DPACK | LOGICAL [INFERÊNCIA] | Sim | Indica se o item foi "empacotado" (associado à função `dPack()`) | `caixa_lib.prg`, `ganlib1.prg` |
| DPREPOS | VARCHAR2 [INFERÊNCIA] | Sim | Pré-posição/reposição do item | nome de campo |
| DPLACA | VARCHAR2(8) [INFERÊNCIA] | Sim | Placa do veículo de transporte na entrega | `ganlib1.prg`: `empty(fcarp_cp->dplaca)` |
| DCONHEC/DROMANEIO | VARCHAR2 [INFERÊNCIA] | Sim | Número do romaneio/manifesto de expedição | nome de campo |
| DTRANSP | VARCHAR2(6) [INFERÊNCIA] | Sim | Código da transportadora | `ganlib1.prg`: `scadcid->dtransp` |
| DRUA | VARCHAR2(10) [INFERÊNCIA] | Sim | Rua/endereço de separação no CD | `despack.prg`: `FCARP_CP->drua` |
| DBOX | VARCHAR2 [INFERÊNCIA] | Sim | Box de separação no CD | nome de campo |
| DUSERPACK | VARCHAR2(10) [INFERÊNCIA] | Sim | Usuário que empacotou o item | nome de campo |
| DTECEL | VARCHAR2 [INFERÊNCIA] | Sim | Indicador de item de telefonia celular (ligação a FCARP_CEL) | nome de campo |
| DCEL | VARCHAR2 [INFERÊNCIA] | Sim | Indicador de item celular (ligação a FCPED_CEL) | `ganlib1.prg`: `fcped_cp->dcel` |
| BUNDLE_ID | VARCHAR2 [INFERÊNCIA] | Sim | Identificador de bundle/kit (integração e-commerce) | nome de campo |
| SR_RECNO | NUMBER | Não | Rowid Oracle | migração Oracle |

### Relacionamentos
- DEMP+DFIL+DPED+DTAB → FCARPED.CEMP/CFIL/CPED/CTAB — cabeçalho do pedido (N:1)
- DCOD, DCODORIG → ECADMAT/MAT — cadastro de produto
- DEMP+DFIL+DPED+DTAB+DCOD(+DFILGQ) → FCARP_UF — alocação por unidade de fulfillment (1:N, ver `PosicionaItemUF()`)
- DEMP+DFIL+DPED+DTAB+DFILGQ+DCOD → FCARPCKD.FEMP/FFIL/FPED/FCODPROD(+FCODCLI) — checagem de restrição de cubagem/entrega
- DEMP+DFIL+DPED+DTAB(+DFILGQ) → FCARP_CEL — dados de linha celular quando DCEL/DTECEL indicam item de telefonia
- DTRANSP → SCADGER (transportadora) `[INFERÊNCIA]`
- Quando o pedido é atendido, o item é espelhado em **FCPED_CP** (mesma estrutura de campos `D*`) através de rotinas como `gan_23f.prg` (`repl demp with ..., dfil with ..., dped with ...` linha 50126)

### Rotinas .prg relevantes
- `ganlib1.prg` — maior volume de uso (844 refs) — cálculos fiscais, packs, comissão
- `ganlib2.prg` — regras de pedido/item (805 refs)
- `ganlib3.prg`/`_new`/`_old` — Cross Docking, checagem de cubagem (`FCARPCKD`), tributação
- `loja.prg` — inclusão de item no pedido de balcão (627 refs)
- `gan_23f.prg` — atendimento/faturamento do item (geração de FCPED_CP)
- `forcapack.prg`, `despack.prg`, `cor_res.prg` — logística de pack/despack e reservas de estoque
- `pr_ped.prg` — orçamento/pré-pedido

### Observações / Inferências assumidas
- A ordem física exata do índice 1 (se `DFILGQ` e `DCOD` fazem parte da chave primária de índice ou apenas
  complementam a busca sequencial) não pôde ser confirmada sem o `.cdx`/DDL — em várias rotinas a busca é feita por
  `DEMP+DFIL+DPED+DTAB` seguida de `DbSkip()` sequencial comparando os demais campos manualmente.
- Muitos campos tributários (DIFAL/FCP/ST) foram adicionados por demandas fiscais pontuais (RFS/PPM) e têm nomes
  auto-explicativos, mas sem comentário de negócio — marcados `[INFERÊNCIA]`.

---

## FCPED_AT

**Propósito de negócio:** **Espelho/arquivo histórico do cabeçalho do pedido após atendimento** ("cabeçalho de
pedidos atendidos" — comentário literal em `ganlib3.prg:17219`). Quando um pedido em `FCARPED` é totalmente
atendido/faturado, seus dados são copiados para FCPED_AT (mesma estrutura de campos `C*` de FCARPED), preservando um
snapshot para consulta de expedição, extrato de vendedor e relatórios, mesmo que o pedido original seja
posteriormente alterado/excluído.

**Prefixo de campos:** `C` (idêntico a FCARPED)

**Chave de consulta / índice principal:** Ordem 1 = `CEMP(1)+CFIL(2)+CPED(7)+CTAB(2)` (mesma estrutura de FCARPED)

### Campos
Estrutura de campos praticamente idêntica à de **FCARPED** (ver seção acima) — confirmado pelo grep de uso (mesmo
conjunto de nomes `C*`: CEMP, CFIL, CPED, CTAB, CFILIAL, CPDT, CDTPRIOR, CCODMOV, CCPGTO, CUSER, CCODCLI, CNOM,
CCVEND, CCODTABOR, CNOP, CHISTP, CRETIRA, CVRFRET, CENC_CP, CVRTOT, CROSS_SHP, CTIPOATEND, CTIPOVENDA, CSISORIG,
DTPREVCOL, DTPREVTRAN, DATACORTE, HORACORTE, etc.) e pela rotina `_copyreg("fcped_at","fcarped",.f.)` que copia
campo a campo de FCARPED para FCPED_AT.

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CEMP, CFIL, CPED, CTAB | idem FCARPED | Não | Chave do pedido atendido | `gan_23f.prg:50100-50118` (INSERT explícito) |
| CFILIAL, CPDT, CDTPRIOR, CCODCLI, CCODMOV, CCPGTO, CCVEND, CVRTOT, CUSER, CNOM, CHISTP, CNOP, CRETIRA, CVRFRET, CENC_CP | idem FCARPED | Sim | Ver descrições em FCARPED | `gan_23f.prg:50100-50118` |
| (demais campos C*) | idem FCARPED | Sim | Réplica dos demais campos de FCARPED via `_copyreg()` | `_copyreg("fcped_at","fcarped",.f.)` |

### Relacionamentos
- CEMP+CFIL+CPED+CTAB → FCARPED (registro de origem, quando ainda existir)
- CEMP+CFIL+CPED+CTAB → FCPED_CP.DEMP/DFIL/DPED/DTAB — itens atendidos (1:N, espelho de FCARP_CP)
- Usada como fonte para extrato de vendas do vendedor (`ss_gan_extrato_vendedor.prg`) e para o BI de vendas (`lib_bi.prg`)

### Rotinas .prg relevantes
- `gan_23f.prg` — geração do registro (208 refs) — função de atendimento de pedido/venda futura
- `ganlib1.prg` / `ganlib2.prg` — consultas e regras de atendimento (405 / 213 refs)
- `lib_bi.prg` — extração para Business Intelligence
- `caixa_at.prg` — atendimento no caixa
- `ss_gan_extrato_vendedor.prg` — extrato de comissão/vendas por vendedor
- `zera_pedloj.prg`, `trans_cd.prg`, `trans_loja.prg` — zeragem/transferência de pedidos entre lojas/CD

### Observações / Inferências assumidas
- Não foi localizada uma rotina única "canônica" de cópia (o padrão `_copyreg("fcped_at","fcarped",...)` aparece em
  múltiplos pontos do código, sugerindo que vários fluxos de atendimento — loja, televendas, e-commerce, Lista de
  Casamento — geram FCPED_AT de forma independente).
- Campos específicos que só existiriam em FCPED_AT (e não em FCARPED) não foram identificados; considera-se a
  estrutura como cópia 1:1 do layout de FCARPED.

---

## FCPED_CP

**Propósito de negócio:** **Espelho/histórico dos itens do pedido após atendimento** — contraparte de FCPED_AT para
o nível de item, mesma relação que FCARP_CP tem com FCARPED. Grava a "fotografia" do item no momento do atendimento
(quantidade efetivamente atendida, tributos aplicados, dados de expedição).

**Prefixo de campos:** `D` (idêntico a FCARP_CP)

**Chave de consulta / índice principal:**
- Ordem 1: `DEMP(1)+DFIL(2)+DPED(7)+DTAB(2)`
- Ordem 2: `DEMP(1)+DFIL(2)+DNF(6)+DSERIE(2)` — consulta por NF de faturamento

### Campos
Estrutura de campos idêntica à de **FCARP_CP** (ver seção acima), confirmada pelo grep de campos únicos (DEMP, DFIL,
DPED, DTAB, DCOD, DQTE, DQTE_AT, DQTE_RES, DUNIT, DAL_ICM, DAL_IPI, DCODORIG, DCODTRANS, DCONHEC, DEDI, DFTEMBUT,
DDESPSRV, DPLACA, DTRANSP, DRUA, DBOX, etc.) e pela cópia direta em `gan_23f.prg:50123-50134`
(`repl demp with nfir, dfil with vfil, dped with vped, dtab with frsaid->stab, dcod with hRegtp:rscod, dqte with
hRegtp:rsqte, dqte_at with dqte, dunit with hRegtp:rsunit, dal_icm with hRegtp:raliqicm, ...`).

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DEMP, DFIL, DPED, DTAB, DCOD | idem FCARP_CP | Não/Sim | Chave do item atendido | `gan_23f.prg:50126-50130` |
| DQTE, DQTE_AT | idem FCARP_CP | Sim | Quantidade pedida / atendida (na criação, `DQTE_AT := DQTE`) | `gan_23f.prg:50131-50132` |
| DUNIT, DAL_ICM | idem FCARP_CP | Sim | Valor unitário faturado, alíquota de ICMS aplicada | `gan_23f.prg:50133-50134` |
| DNF, DSERIE | NUMBER(6)/VARCHAR2(2) | Sim | NF que faturou o item (chave de ordem 2) | `api-expedition.prg:2040` |
| (demais campos D*) | idem FCARP_CP | Sim | Réplica dos demais campos tributários/logísticos de FCARP_CP | uso análogo confirmado por grep |

### Relacionamentos
- DEMP+DFIL+DPED+DTAB → FCPED_AT (cabeçalho espelhado)
- DEMP+DFIL+DNF+DSERIE → FRSAID (NF de saída que faturou o item)
- DCOD → ECADMAT/MAT
- DEMP+DFIL+DPED+DTAB(+DFILGQ) → FCPED_CEL — dados de linha celular do item atendido

### Rotinas .prg relevantes
- `ganlib1.prg` (272 refs), `ganlib2.prg` (174 refs), `ganlib6.prg` — regras de atendimento/tributação
- `gan_1.prg`, `gan_23f.prg` — geração do item atendido a partir de FCARP_CP/FRSCOMP
- `lib_bi.prg` — extração para BI
- `api-expedition.prg`, `api-sitef.prg`, `api-billing-printer.prg` — integrações de expedição/impressão/pagamento

### Observações / Inferências assumidas
- Mesma ressalva de FCPED_AT: layout tratado como cópia funcional de FCARP_CP; divergências pontuais de campos não
  foram exaustivamente comparadas campo a campo.

---

## FCPED_CEL

**Propósito de negócio:** Dados de **linha de telefonia celular vendida/atendida** dentro de um item de pedido já
atendido (contraparte "atendido" de `FCARP_CEL`, análoga à relação FCPED_CP/FCARP_CP). Guarda IMEI, operadora,
plano, valores de venda/custo e dados de portabilidade/chip.

**Prefixo de campos:** `L`

**Chave de consulta / índice principal:** `LEMP(1)+LFIL(2)+LPED(7)+LTAB(2)` `[INFERÊNCIA parcial]` — confirmado por
`fcped_cel->(DbSeek(Str(nfir,1)+bfil+Str(bped,7)+btab))` (`gan_89.prg:49052`); há também busca alternativa por
`LIMEI` diretamente a partir do estoque de IMEI (`hex_est->ehex`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| LEMP | NUMBER(1) | Não | Código da empresa | `gan_89.prg:49052` |
| LFIL | VARCHAR2(2) | Não | Filial | idem |
| LPED | NUMBER(7) | Não | Número do pedido | idem |
| LTAB | VARCHAR2(2) | Não | Tabela do pedido | idem |
| LFILGQ | VARCHAR2(2) [INFERÊNCIA] | Sim | Filial do CD que atendeu o item | análogo a `FCARP_CP.DFILGQ` |
| LCOD | VARCHAR2(14) [INFERÊNCIA] | Sim | Código do produto (aparelho/chip) | análogo a `DCOD` |
| LIMEI | VARCHAR2(20) [INFERÊNCIA] | Sim | Número IMEI do aparelho | `gan_89.prg:49038,49237`: busca por `hex_est->ehex` |
| LOPER | VARCHAR2 [INFERÊNCIA] | Sim | Operadora de telefonia | nome de campo |
| LOPERATU | VARCHAR2 [INFERÊNCIA] | Sim | Operadora atual (portabilidade) | nome de campo |
| LPLANO | VARCHAR2 [INFERÊNCIA] | Sim | Código/nome do plano vendido | `gan_89.prg`: "pegar o preco do plano" |
| LPRECO | NUMBER(13,2) [INFERÊNCIA] | Sim | Preço de venda do plano/linha | `gan_89.prg:49340`: "valor vendido" |
| LPRECOAVUL | NUMBER(13,2) [INFERÊNCIA] | Sim | Preço avulso (sem plano/pacote) | nome de campo |
| LPRECOPRE | NUMBER(13,2) [INFERÊNCIA] | Sim | Preço "pré" (pré-pago) | nome de campo |
| LPRICING | VARCHAR2 [INFERÊNCIA] | Sim | Regra/tabela de pricing aplicada | nome de campo |
| LVALBASE / LVALCUS / LVALNEW / LVALST | NUMBER [INFERÊNCIA] | Sim | Valor base/custo/novo/ICMS-ST da linha | nomes de campo |
| LICMCUS / LICMST | NUMBER [INFERÊNCIA] | Sim | ICMS de custo / ICMS-ST | nomes de campo |
| LCOFINS / LPIS | NUMBER [INFERÊNCIA] | Sim | Valores de COFINS/PIS | nomes de campo |
| LCOMIS / LVRCOMIS | NUMBER [INFERÊNCIA] | Sim | Comissão / valor de comissão | nomes de campo |
| LCONTRATO | VARCHAR2 [INFERÊNCIA] | Sim | Número do contrato com a operadora | nome de campo |
| LDDD | VARCHAR2(3) [INFERÊNCIA] | Sim | DDD da linha | nome de campo |
| LFONE | VARCHAR2(15) [INFERÊNCIA] | Sim | Número da linha telefônica | nome de campo |
| LDESCCUS | VARCHAR2 [INFERÊNCIA] | Sim | Descrição do custo | nome de campo |
| LDTAPROV | DATE [INFERÊNCIA] | Sim | Data de aprovação (crédito/portabilidade) | nome de campo |
| LEMPNFCUS / LFILNFCUS / LNFCUS | VARCHAR2/NUMBER [INFERÊNCIA] | Sim | Empresa/filial/número da NF de custo | nomes de campo |
| LNFVEN | NUMBER [INFERÊNCIA] | Sim | Número da NF de venda | nome de campo |
| LREBFIN | VARCHAR2 [INFERÊNCIA] | Sim | Rebate financeiro | nome de campo |
| LCODPLA / LCODPLACAL / LCODREB | VARCHAR2 [INFERÊNCIA] | Sim | Códigos de plano/cálculo/rebate | nomes de campo |
| LTECEL | VARCHAR2 [INFERÊNCIA] | Sim | Tecnologia da linha (3G/4G/5G) `[INFERÊNCIA]` | nome de campo |
| LTIP | VARCHAR2 [INFERÊNCIA] | Sim | Tipo de linha (pré/pós-pago) `[INFERÊNCIA]` | nome de campo |
| LVEND | VARCHAR2 [INFERÊNCIA] | Sim | Vendedor da linha | nome de campo |
| LVPCPOS / LVPCPRE | NUMBER [INFERÊNCIA] | Sim | Valor de venda pós-pago/pré-pago | nomes de campo |

### Relacionamentos
- LEMP+LFIL+LPED+LTAB → FCPED_AT/FCPED_CP — pedido/item de telefonia atendido
- LIMEI → estoque de IMEI (`hex_est`/`ehex`)

### Rotinas .prg relevantes
- `ganlib2.prg` (120 refs), `gan_23f.prg` (92 refs), `gan_89.prg` (47 refs) — venda/atendimento de linha celular
- `ger_extrvend.prg` — extrato de vendas
- `rpreco.prg` — precificação (compartilha lógica de condição de pagamento com ECPG_CP)

### Observações / Inferências assumidas
- A grande maioria dos campos de FCPED_CEL/FCARP_CEL não possui comentário de negócio explícito; a descrição foi
  inferida pelo nome do campo e pelo domínio (venda de linha celular/plano). Recomenda-se validação funcional.

---

## FCARP_UF

**Propósito de negócio:** Registro de **alocação de item do pedido por "unidade de fulfillment"** — permite que a
quantidade de um único item de `FCARP_CP` seja dividida entre diferentes unidades/CDs/lojas que efetivamente
atenderão/expedirão aquela quantidade (Cross Docking, Click & Collect, ressuprimento). Cada linha em FCARP_UF
representa "esta quantidade deste item será atendida por esta filial/NF de transferência".

**Prefixo de campos:** `UF`

**Chave de consulta / índice principal:** Ordem 1 (confirmada em `libregime.prg:PosicionaItem`):
`UFEMP(1)+UFFIR(2)+UFPED(7)+UFTAB(2)+UFCOD(14)+UFQTE` — busca via `query("select sr_recno from FCARP_UF where
ufemp=? AND uffir=? AND ufped=? AND uftab=? AND ufcod=? AND ufqte=?")`. Ordem 2 usada em `cor_item_uf.prg` para
correção sem quantidade (`DbSetOrder(2)`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| UFEMP | NUMBER(1) | Não | Código da empresa | `libregime.prg:1820` |
| UFFIR | VARCHAR2(2) | Não | Filial do pedido (equivalente a DFIL) | `libregime.prg:1820` |
| UFPED | NUMBER(7) | Não | Número do pedido (FK FCARP_CP.DPED) | `libregime.prg:1820` |
| UFTAB | VARCHAR2(2) | Não | Tabela do pedido | `libregime.prg:1820` |
| UFCOD | VARCHAR2(14) | Não | Código do produto (FK FCARP_CP.DCOD) | `libregime.prg:1820` |
| UFQTE | NUMBER(7,2) [INFERÊNCIA precisão] | Não | Quantidade alocada a esta unidade de atendimento | `libregime.prg:1820`; `trocas.prg:378` |
| UFDT | DATE [INFERÊNCIA] | Sim | Data da alocação | nome de campo |
| UFDTENTR | DATE [INFERÊNCIA] | Sim | Data de entrada/recebimento | nome de campo |
| UFATEND | VARCHAR2(2) [INFERÊNCIA] | Sim | Filial/unidade que atenderá esta quantidade | nome de campo |
| UFNF | NUMBER(6) [INFERÊNCIA] | Sim | Número da NF de transferência/atendimento | `trans_cd.prg` |
| UFNFTR | NUMBER(6) [INFERÊNCIA] | Sim | Número da NF de transferência (CD → filial) | nome de campo; `trans_cd.prg:187` (`cSqlMain += " FROM FCARP_UF A " // Apenas o que nao gerou TS`) |
| UFRUA | VARCHAR2(10) [INFERÊNCIA] | Sim | Rua de separação no CD | `despack.prg:479` |
| UFBOX | VARCHAR2 [INFERÊNCIA] | Sim | Box de separação | nome de campo |
| UFPACK | LOGICAL [INFERÊNCIA] | Sim | Indica se esta alocação já foi empacotada | `gan_467.prg:32221` |
| UFCUPON | NUMBER [INFERÊNCIA] | Sim | Número do cupom (processo antigo de venda) | `trans_cd.prg:253`: "qdo o processo antigo" |
| UFILGQ | VARCHAR2(2) [INFERÊNCIA] | Sim | Filial GQ (CD de origem, análogo a DFILGQ) | nome de campo |
| UFUNIT | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor unitário desta alocação | nome de campo |

### Relacionamentos
- UFEMP+UFFIR+UFPED+UFTAB+UFCOD → FCARP_CP.DEMP/DFIL/DPED/DTAB/DCOD — item de origem (N:1, várias linhas de UF podem corresponder a um único item de FCARP_CP quando dividido entre unidades)
- UFNF/UFNFTR → FRSAID/NF de transferência entre CD e filial
- Consumida no fluxo de Cross Docking (`FCARPED.CROSS_SHP="S"`) e Click & Collect

### Rotinas .prg relevantes
- `libregime.prg` — função central `PosicionaItem()`/`PosicionaItemUF()`/`PosicionaItemCP()` (69 refs)
- `ganlib1.prg` — regras de estoque/reserva (79 refs)
- `cor_fcarp_uf.prg`, `cor_item_uf.prg` — correção/conciliação de alocação (Estoque Negativo, CH0135755)
- `trans_cd.prg` — transferência entre CD e loja (monitoramento de Cross Docking)
- `forcapack.prg`, `despack.prg`, `estoqmin.prg` — pack/despack e reposição de estoque mínimo
- `api-order.prg` — geração da alocação a partir do pedido e-commerce

### Observações / Inferências assumidas
- "UF" no nome da tabela não se refere a Unidade Federativa; pelo padrão de uso (alocação de quantidade de item por
  filial/CD atendente) foi interpretado como "Unidade de Fulfillment/Atendimento" `[INFERÊNCIA]`.
- Vários campos de UFNF/UFNFTR/UFCUPON aparecem em comentários como "processo antigo" — podem estar parcialmente
  obsoletos nas versões mais recentes do fluxo de Cross Docking.

---

## FCARP_CEL

**Propósito de negócio:** Dados de **linha de telefonia celular vendida** para um item do pedido **ainda ativo**
(antes do atendimento) — contraparte de `FCPED_CEL`. Mesmo propósito de negócio: IMEI, operadora, plano, valores.

**Prefixo de campos:** `L`

**Chave de consulta / índice principal:** `LEMP(1)+LFIL(2)+LPED(7)+LTAB(2)(+LFILGQ)` — confirmado em
`ganlib2.prg:12300`: `fcarp_cel->(DbSeek(str(pemp,1)+pfil+str(pped,7)+ptab+pfilgq))`; também consultada por
`DEMP+DFIL+DPED+DTAB(+DFILGQ+DCOD)` a partir de FCARP_CP (`checa_pedido_paf.prg:244`, `envia_pedido_paf.prg:312`).

### Campos
Estrutura de campos idêntica à de **FCPED_CEL** (ver seção acima): LEMP, LFIL, LPED, LTAB, LFILGQ, LCOD, LIMEI,
LOPER, LOPERATU, LPLANO, LPRECO, LPRECOAVUL, LPRECOPRE, LPRICING, LVALBASE, LVALCUS, LVALNEW, LVALST, LICMCUS,
LICMST, LCOFINS, LPIS, LCOMIS, LVRCOMIS, LCONTRATO, LDDD, LFONE, LNUMCEL, LNUMADD, LNUMBANCO, LNOMEBCO, LAGBANCO,
LCONTABCO, LFORMAPGTO, LRECEBCTA, LICCID, LIDOPER, LOBS1, LOBS2, LOBS3, LTECEL, LTIP, LTIPOPL, LTROCACHIP,
LUSRCONTRA, LVEND, LDIAVENC, LCODOPER, LCODPLA, LCODREB.

| Campo (destaque) | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| LEMP, LFIL, LPED, LTAB, LFILGQ | idem FCPED_CEL | Não/Sim | Chave (pedido ainda ativo) | `ganlib2.prg:12300` |
| LNUMCEL | VARCHAR2(15) [INFERÊNCIA] | Sim | Número da linha celular contratada | nome de campo |
| LNUMADD | VARCHAR2 [INFERÊNCIA] | Sim | Linha adicional | nome de campo |
| LNUMBANCO / LNOMEBCO / LAGBANCO / LCONTABCO / LRECEBCTA | VARCHAR2 [INFERÊNCIA] | Sim | Dados bancários para recebimento de comissão/rebate da operadora | nomes de campo |
| LFORMAPGTO | VARCHAR2(2) [INFERÊNCIA] | Sim | Forma de pagamento do plano | nome de campo |
| LTROCACHIP | LOGICAL [INFERÊNCIA] | Sim | Indica troca de chip (portabilidade) | nome de campo |
| LTIPOPL | VARCHAR2 [INFERÊNCIA] | Sim | Tipo de plano | nome de campo |
| LUSRCONTRA | VARCHAR2(10) [INFERÊNCIA] | Sim | Usuário que fez a contratação | nome de campo |
| LDIAVENC | NUMBER [INFERÊNCIA] | Sim | Dia de vencimento da fatura da linha | nome de campo |
| LICCID | VARCHAR2(22) [INFERÊNCIA] | Sim | ICCID do chip SIM | nome de campo |
| LOBS1/LOBS2/LOBS3 | VARCHAR2 [INFERÊNCIA] | Sim | Observações | nomes de campo |

### Relacionamentos
- LEMP+LFIL+LPED+LTAB(+LFILGQ) → FCARPED / FCARP_CP — pedido/item de origem (venda de linha celular)
- Ao atender o pedido, espelhado para FCPED_CEL

### Rotinas .prg relevantes
- `ganlib4.prg` (31 refs), `loja.prg` (29 refs), `ganlib2.prg` (27 refs) — venda de linha no balcão
- `checa_pedido_paf.prg`, `envia_pedido_paf.prg` — envio/checagem para o PAF-ECF (fiscal)
- `caixa_lib.prg` — baixa/fechamento no caixa
- `lib_m1.prg` — integração Projeto M1

### Observações / Inferências assumidas
- Idêntica ressalva de FCPED_CEL quanto à falta de comentários de negócio para a maioria dos campos.

---

## FCARPPRES

**Propósito de negócio:** **Previsão/promessa de entrega do pedido** (cabeçalho, 1:1 com o pedido) — data prevista
de entrega, janela de entrega, lead time de transporte, tipo de entrega (agendada/expressa) e data prevista de
expedição/geração de NF. Usada pelas regras de "Lei da Entrega"/SLA de logística.

**Prefixo de campos:** `P`

**Chave de consulta / índice principal:**
- Ordem 1: `PCOD` (código sequencial próprio do registro de previsão)
- Ordem 2: `PEMP(1)+PFIL(2)+PPED(7)+PTAB(2)` (por pedido, mais usada)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PCOD | NUMBER(10) | Não | Código sequencial do registro (chave técnica) | `ganlib2.prg:23576,85700` (`dbseek(str(codigo,10))`) |
| PEMP | NUMBER(1) | Sim | Código da empresa | ordem 2 |
| PFIL | VARCHAR2(2) | Sim | Filial | ordem 2 |
| PPED | NUMBER(7) | Sim | Número do pedido (FK FCARPED.CPED) | ordem 2 |
| PTAB | VARCHAR2(2) | Sim | Tabela do pedido | ordem 2 |
| PCLI | VARCHAR2(7) [INFERÊNCIA] | Sim | Código do cliente | nome de campo |
| PDTPED | DATE [INFERÊNCIA] | Sim | Data do pedido | nome de campo |
| PDTENTREGA | DATE | Sim | Data prevista de entrega | `ganlib5.prg:15128`: `dtPrevEnt` |
| PPERIODO | VARCHAR2(10) | Sim | Descrição do período de entrega (janela, 10 caracteres) | `ganlib5.prg:15129` |
| IDPERIODO | VARCHAR2 | Sim | Identificador do período de entrega (integração logística) | `ganlib5.prg:15130` |
| PDTPREGNF | DATE | Sim | Data prevista de geração da NF | `ganlib5.prg:15131` |
| PDTPREVEXP | DATE | Sim | Data prevista de expedição | `ganlib5.prg:15132` |
| PLEADTRANS | NUMBER [INFERÊNCIA] | Sim | Lead time de transporte, em dias corridos | `ganlib5.prg:15133` |
| PDTPREINI | DATE | Sim | Data prevista de entrega — início da janela | `ganlib5.prg:15134` |
| PDIASENT | NUMBER [INFERÊNCIA] | Sim | Dias úteis para entrega | `ganlib5.prg:15135` |
| DESCTPENTR | VARCHAR2(25) | Sim | Tipo de entrega (ex: "Agendada Expressa") | `ganlib5.prg:15136` |
| CDENTRORI | VARCHAR2 [INFERÊNCIA] | Sim | Tipo de entrega original (antes de alteração) | `ganlib5.prg:15137` |
| PDIASENT / PLEADTRANS | — | — | (ver acima) | — |
| PCODTRANSP | VARCHAR2(10) [INFERÊNCIA] | Sim | Código da transportadora | nome de campo |
| PVRSIMB | NUMBER [INFERÊNCIA] | Sim | Valor simbólico do frete/entrega | nome de campo |
| PPERIODO / PSEQ | NUMBER [INFERÊNCIA] | Sim | Sequência do registro de previsão (quando há mais de um por pedido) | nome de campo |
| TIPCORREIO | VARCHAR2 [INFERÊNCIA] | Sim | Indicador de envio via Correios | nome de campo |
| IDSHIPPING | VARCHAR2 [INFERÊNCIA] | Sim | Identificador de shipping (Click & Collect/Cross Docking) | nome de campo |

### Relacionamentos
- PEMP+PFIL+PPED+PTAB → FCARPED.CEMP/CFIL/CPED/CTAB — pedido (1:1)
- PCOD → FCARPPRESI.ICODC — itens da previsão de entrega (1:N)
- PCLI → SCADGER.RCOD; `scadgere->(dbseek(fcarped->cpres))`/endereço de entrega (`ganlib1.prg:81176`)

### Rotinas .prg relevantes
- `ganlib2.prg` (181 refs) — regras de previsão de entrega/expedição
- `ganlib4.prg` (56 refs)
- `ganlib5.prg` — atualização de previsão a partir de integração Cross Docking (TerraInHD)
- `trocas.prg`, `loja.prg`, `qgconlim.prg` — consumo da previsão em trocas e conferência de limite de crédito

### Observações / Inferências assumidas
- Alguns campos (PPERIODO vs PSEQ) parecem se sobrepor em função; sem DDL não é possível confirmar se PSEQ é
  realmente parte da chave alternativa ou campo de controle interno.

---

## FCARPPRESI

**Propósito de negócio:** **Itens da previsão de entrega** (1:N com FCARPPRES) — vincula cada item do pedido à sua
previsão de entrega/expedição individual (relevante quando um pedido tem entregas fracionadas por item/conjunto).

**Prefixo de campos:** `I`

**Chave de consulta / índice principal:**
- Ordem 2: `ICODC` (FK para FCARPPRES.PCOD) — `fcarppresi->(dbseek(str(fcarppres->pcod,10)))`
- Ordem 3: `IEMP(1)+IFIL(2)+IPED(7)+ITAB(2)` — por pedido

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ICODC | NUMBER(10) | Não | Código da previsão de cabeçalho (FK FCARPPRES.PCOD) | `ganlib2.prg:22951,23172,85784` |
| ICOD | NUMBER(10) [INFERÊNCIA] | Sim | Código sequencial próprio do item de previsão | `ganlib3_old.prg:58073`: `str(icodc,10)+str(icod,10)` (ordem 2 alternativa) |
| IEMP | NUMBER(1) | Sim | Código da empresa | ordem 3 |
| IFIL | VARCHAR2(2) | Sim | Filial | ordem 3 |
| IPED | NUMBER(7) | Sim | Número do pedido | ordem 3 |
| ITAB | VARCHAR2(2) | Sim | Tabela do pedido | ordem 3 |
| ICODPRO | VARCHAR2(14) [INFERÊNCIA] | Sim | Código do produto (FK ECADMAT) | `ganlib3_old.prg:58087`: `PegaDiasPack(..., fcarppresi->icodpro)` |
| IQTE | NUMBER(7,2) [INFERÊNCIA] | Sim | Quantidade prevista para entrega | nome de campo |
| INFREM | NUMBER(6) [INFERÊNCIA] | Sim | Número da NF de remessa | nome de campo |
| ISERIEREM | VARCHAR2(2) [INFERÊNCIA] | Sim | Série da NF de remessa | nome de campo |

### Relacionamentos
- ICODC → FCARPPRES.PCOD — cabeçalho da previsão (N:1)
- IEMP+IFIL+IPED+ITAB → FCARPED — pedido
- ICODPRO → ECADMAT/MAT — produto

### Rotinas .prg relevantes
- `ganlib2.prg` (118 refs), `ganlib4.prg` (45 refs)
- `trocas.prg`, `qgconlim.prg` — uso em rotinas de troca e conferência de limite
- `lcasam.prg` — Lista de Casamento

### Observações / Inferências assumidas
- A composição exata da ordem 2 (`str(icodc,10)+str(icod,10)`) sugere que ICOD é um subsequencial dentro do
  cabeçalho ICODC, mas o significado de negócio específico não foi documentado em comentário.

---

## FCARPCKD

**Propósito de negócio:** **Restrição de cubagem/medidas para entrega** por produto+cliente — armazena as medidas do
produto (com e sem embalagem) e flags de viabilidade de entrega (necessidade de escada, elevador, corredor largo,
retirar portas/portões, batentes) usadas para alertar o vendedor/expedição sobre dificuldades logísticas de entrega
de itens volumosos (móveis grandes).

**Prefixo de campos:** `F`

**Chave de consulta / índice principal:** `FEMP(1)+FFIL(2)+FPED(7)+FCODPROD(14)+FCODCLI` — `Fcarpckd->(DbSeek(Str(nFir,1)+cFilialCheck+Str(nPedidoCheck,7)+cCodProduto+cCodCli))` (`ganlib3.prg:70043`)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| FEMP | NUMBER(1) | Não | Código da empresa | `ganlib3.prg:70043` |
| FFIL | VARCHAR2(2) | Não | Filial | idem |
| FPED | NUMBER(7) | Não | Número do pedido | idem |
| FCODPROD | VARCHAR2(14) | Não | Código do produto (FK ECADMAT) | idem |
| FCODCLI | VARCHAR2(7) | Não | Código do cliente | idem |
| FCOMP | NUMBER(7,2) | Sim | Comprimento do produto **com** embalagem | `ganlib1.prg:49963`: "COM EMBAL: Compr" |
| FALTURA | NUMBER(7,2) | Sim | Altura **com** embalagem | `ganlib1.prg:49963` |
| FLARGURA | NUMBER(7,2) | Sim | Largura **com** embalagem | `ganlib1.prg:49964` |
| FCOMP2 | NUMBER(7,2) | Sim | Comprimento **sem** embalagem | `ganlib1.prg:49966`: "SEM EMBAL: Compr" |
| FALTURA2 | NUMBER(7,2) | Sim | Altura **sem** embalagem | `ganlib1.prg:49966` |
| FLARGURA2 | NUMBER(7,2) | Sim | Largura **sem** embalagem | `ganlib1.prg:49967` |
| FPORTAS | VARCHAR2(1) [INFERÊNCIA] | Sim | Necessidade de retirar porta/portão para entrega | `ganlib1.prg:49969`: "PORTA OU PORTAO" (decodificado por `F_Restr_Decod`) |
| FESCADA | VARCHAR2(1) [INFERÊNCIA] | Sim | Necessidade de subir escada | `ganlib1.prg:49969` |
| FELEVADOR | VARCHAR2(1) [INFERÊNCIA] | Sim | Uso/restrição de elevador | `ganlib1.prg:49971` |
| FCORREDOR | VARCHAR2(1) [INFERÊNCIA] | Sim | Restrição de corredor estreito | `ganlib1.prg:49971` |
| FBATENTES | VARCHAR2(1) [INFERÊNCIA] | Sim | Restrição de batentes/vãos de porta | `ganlib1.prg:49973` |
| FMEDIDASOK | VARCHAR2(1) [INFERÊNCIA] | Sim | Indicador consolidado de "medidas OK" para entrega | `ganlib1.prg:49973` |

### Relacionamentos
- FCODPROD → ECADMAT/MAT — produto
- FCODCLI → SCADGER.RCOD — cliente (endereço de entrega)
- FEMP+FFIL+FPED → FCARPED/FCARP_CP — pedido/item verificado na tela de checagem de restrição de cubagem antes da venda

### Rotinas .prg relevantes
- `ganlib1.prg` (31 refs) — telas de checagem de restrição (`aCheckList`/`aCheckPedido`) durante a venda
- `ganlib3.prg`/`_new`/`_old` (54 refs cada) — checagem consolidada por produto+cliente

### Observações / Inferências assumidas
- Os valores de FPORTAS/FESCADA/FELEVADOR/FCORREDOR/FBATENTES/FMEDIDASOK são decodificados por uma função auxiliar
  `F_Restr_Decod()` não localizada no escopo grepado; assume-se codificação simples (S/N ou 0/1/2) `[INFERÊNCIA]`.
- "CKD" no nome provavelmente abrevia um termo de checagem ("Check(ed)") — não confirmado.

---

## ECPG_CP

**Propósito de negócio:** Cadastro de **condições de pagamento de compra** (fornecedor) — contraparte de `TCPG_VEN`
(vendas) para o módulo de compras/custo. Usada no cálculo de preço/custo (`rpreco.prg`, `rcusto_simpl.prg`) para
determinar prazo médio de pagamento a fornecedor e se a condição é de parcela única.

**Prefixo de campos:** `G`

**Chave de consulta / índice principal:** Ordem 1 = `GCOD`

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| GCOD | VARCHAR2(2) [INFERÊNCIA tamanho] | Não | Código da condição de pagamento de compra (chave) | `ganlib2.prg:83699`; `revetbe.prg:111` |
| GDESC | VARCHAR2(40) [INFERÊNCIA] | Sim | Descrição da condição | nome de campo |
| GDPGTO | NUMBER(3) [INFERÊNCIA] | Sim | Período desejado em dias (prazo de pagamento) | `rpreco.prg:2354`: "// Periodo desejado em dias" |
| GDIAQT | NUMBER(3) [INFERÊNCIA] | Sim | Intervalo em dias entre parcelas | nome de campo, análogo a `TCPG_VEN.VDIAQT` |
| GFIX | LOGICAL | Sim | .T. = parcela única | `rpreco.prg:2357`: "// Se True, parcela unica" |
| GQUOT | NUMBER(2) [INFERÊNCIA] | Sim | Quantidade de parcelas | nome de campo, análogo a `TCPG_VEN.VQUOT` |
| QQUOT | NUMBER(2) [INFERÊNCIA] | Sim | Campo relacionado a quantidade de parcelas (uso não totalmente esclarecido) `[INFERÊNCIA]` | nome de campo |
| GVENDOR | VARCHAR2 [INFERÊNCIA] | Sim | Fornecedor associado/vendor (integração) | nome de campo |
| GCODSAP | VARCHAR2 [INFERÊNCIA] | Sim | Código equivalente no SAP | nome de campo |

### Relacionamentos
- GCOD referenciado a partir de `EFHPROD.HCPGTO` (`cadprod_corp.prg:324`, `gera_iso008.prg:350`) e de `jcomp->pcpgto` (compras, `ganlib5.prg`)
- Usada em cálculo de custo/preço (`rpreco.prg`, `rcusto_simpl.prg`) e fluxo de caixa projetado (`gera_fluxocaixa.prg`)

### Rotinas .prg relevantes
- `ganlib1.prg` (33 refs)
- `gan_467.prg`/`gan_467_old.prg` (29 refs cada)
- `ganlib5.prg` (25 refs) — compras
- `gan_supply.prg`, `rpreco_simpl.prg`, `rpreco.prg`, `rcusto_simpl.prg` — precificação/custo
- `gera_fluxocaixa.prg` — projeção de fluxo de caixa de contas a pagar
- `revetbe.prg` — regras de "revenda"/entrada de mercadoria

### Observações / Inferências assumidas
- Apesar de listada no domínio deste documento, ECPG_CP é conceitualmente **condição de pagamento de Compras**
  (contas a pagar/custo), não de recebíveis; documentada por completude e por sua simetria estrutural com
  `TCPG_VEN`.

---

## RETNFURA

**Propósito de negócio:** Registro de **retorno de contato via URA** (Unidade de Resposta Audível/discador
automático) para confirmação/agendamento de entrega de mercadoria vinculada a uma NF de venda. Cada linha representa
uma tentativa de contato telefônico importada de arquivo (discador), com status de retorno do cliente.

**Prefixo de campos:** `R`

**Chave de consulta / índice principal:** Ordem 3 = `REMPRESA(1)+RFILIAL(2)+RNOTA(6)+RSERIE(2)`

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RNOMEARQ | VARCHAR2(40) [INFERÊNCIA] | Sim | Nome do arquivo de importação do discador/URA | `ganlib3_new.prg:5289`: "// Nome do Arquivo" |
| REMPRESA | NUMBER(1) | Não | Empresa | `ganlib3_new.prg:5290`; ordem 3 |
| RFILIAL | VARCHAR2(2) | Não | Filial | `ganlib3_new.prg:5291`; ordem 3 |
| RNOTA | NUMBER(6) | Não | Número da NF de venda | `ganlib3_new.prg:5292`: "// Nota"; ordem 3 |
| RSERIE | VARCHAR2(2) | Não | Série da NF | `ganlib3_new.prg:5293`; ordem 3 |
| RTEL | VARCHAR2(15) [INFERÊNCIA] | Sim | Telefone de contato discado | `ganlib3_new.prg:5294`: "// Telefone de Contato" |
| RDATA | DATE | Sim | Data da ligação/importação | `ganlib3_new.prg:5295`: "// Data Ligação/Importação" |
| RDT_HORA | VARCHAR2(21) [INFERÊNCIA tamanho] | Sim | Data+hora formatada (concatenação de exibição) | `ganlib3_new.prg:5296` |
| RSTATUS | VARCHAR2(1) | Sim | Status de retorno da ligação (código do discador) | `ganlib3_new.prg:5297`: "// Status de Retorno" |
| RCODIGO | VARCHAR2(7) [INFERÊNCIA] | Sim | Código do cliente (FK SCADGER.RCOD) | `ganlib3_new.prg:5298`: "// Codigo Cliente" |
| RNOME | VARCHAR2(60) [INFERÊNCIA] | Sim | Nome do cliente (denormalizado) | `ganlib3_new.prg:5299`: "// Nome Cliente" |
| RTIPDOC | VARCHAR2(2) [INFERÊNCIA] | Sim | Tipo da NF (FK FRSAID.STIPDOC) | `ganlib3_new.prg:5300`: "// Tipo da Nota Fiscal" |
| RTABELA | VARCHAR2(2) [INFERÊNCIA] | Sim | Tabela da filial da NF (FK FRSAID.STAB) | `ganlib3_new.prg:5301`: "// Tabela da Filial da Nota Fiscal" |
| RLOGIN | VARCHAR2(10) [INFERÊNCIA] | Sim | Login do usuário que processou o retorno | `ganlib3_new.prg:5302`: "// Login da usuario" |
| RFORC_ENV | VARCHAR2(1) | Sim | Flag de "forçar envio" (reenvio para discador) | `ganlib3_new.prg:5303` |
| RRESP | VARCHAR2(1) | Sim | Resposta do cliente (ex: "9" = "entrar em contato p/ agendar entrega") | `ganlib3_new.prg:5306` |
| RREAGENDAR | VARCHAR2(1)/LOGICAL [INFERÊNCIA] | Sim | Indicador de necessidade de reagendamento da entrega | nome de campo |
| RCODIGO | — | — | (ver acima) | — |

### Relacionamentos
- REMPRESA+RFILIAL+RNOTA+RSERIE → FRSAID (NF de venda cuja entrega está sendo confirmada)
- RCODIGO → SCADGER.RCOD (cliente)
- RTIPDOC, RTABELA → FRSAID.STIPDOC/STAB (denormalizados no momento da importação)

### Rotinas .prg relevantes
- `ganlib3_new.prg` (33 refs) — rotina de importação do arquivo do discador/URA (linhas ~5226-5310)
- `gan_23f.prg` (61 refs) — consumo do status de retorno no fluxo de atendimento/expedição

### Observações / Inferências assumidas
- "URA" no nome da tabela confirma-se pelo contexto (discador automático, arquivo de retorno, status de contato) —
  não há tabela de domínio (lookup) de `RSTATUS`/`RRESP` localizada no escopo grepado; valores conhecidos:
  `RRESP="9"` → "entrar em contato p/ agendar entrega".

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    SCADGER ||--o{ FCARPED : "CCODCLI / CPRES"
    SCADGER ||--o{ TCREC : "RCLI"
    SCADGER ||--o{ RETNFURA : "RCODIGO"
    GANEMP ||--o{ TCREC : "REMP/RFIL"

    FCARPED ||--o{ FCARP_CP : "CEMP+CFIL+CPED+CTAB"
    FCARPED ||--o| FCARPPRES : "CEMP+CFIL+CPED+CTAB = PEMP+PFIL+PPED+PTAB"
    FCARPED ||--o{ FCPGMULT : "CEMP+CFIL+CPED+CTAB = PEMP+PFIL+PPED+PTAB"
    FCARPED ||--o{ TCREC : "CPED/CTAB = RPED/RTAB"
    FCARPED }o--|| TCPG_VEN : "CCPGTO = VCOD"
    FCARPED ||--o| FCPED_AT : "espelho pos-atendimento (_copyreg)"

    FCARP_CP }o--|| FCARPED : "DEMP+DFIL+DPED+DTAB"
    FCARP_CP ||--o{ FCARP_UF : "DEMP+DFIL+DPED+DTAB+DCOD"
    FCARP_CP ||--o| FCARPCKD : "DEMP+DFIL+DPED+FCODPROD+FCODCLI"
    FCARP_CP ||--o| FCARP_CEL : "DEMP+DFIL+DPED+DTAB (item celular)"
    FCARP_CP ||--o| FCPED_CP : "espelho pos-atendimento"

    FCARPPRES ||--o{ FCARPPRESI : "PCOD = ICODC"
    FCARPPRESI }o--|| FCARPED : "IEMP+IFIL+IPED+ITAB"

    FCPED_AT ||--o{ FCPED_CP : "CEMP+CFIL+CPED+CTAB"
    FCPED_CP ||--o| FCPED_CEL : "DEMP+DFIL+DPED+DTAB (item celular atendido)"
    FCPED_CP }o--|| FRSAID : "DEMP+DFIL+DNF+DSERIE"

    TCPG_VEN ||--o{ TCREC : "VCOD = RCPGTO"
    TCPG_VEN ||--o{ ERENT : "VCOD = TCPGTO"
    TCPG_VEN ||--o{ FRSAID : "VCOD = SCPGTO"

    ECPG_CP ||--o{ EFHPROD : "GCOD = HCPGTO (compras)"

    FRSAID ||--o{ TCREC : "REMP+RFIL+RDOCNUM+RSERIE"
    FRSAID ||--o{ RETNFURA : "REMPRESA+RFILIAL+RNOTA+RSERIE"
    FRSERV ||--o{ TCREC : "GCHAVESERV = RCHAVESERV"

    TCTP }o--|| SCADGER : "TPFOR (fornecedor/transportadora)"

    ECADMAT ||--o{ FCARP_CP : "DCOD"
    ECADMAT ||--o{ FCARPCKD : "FCODPROD"
    ECADMAT ||--o{ FCARPPRESI : "ICODPRO"
```
