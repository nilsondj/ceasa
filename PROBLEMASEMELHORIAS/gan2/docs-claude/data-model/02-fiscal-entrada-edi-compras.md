# Domínio: Tabelas Fiscais de Entrada e EDI de Compras/Fornecedores

> Documento reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do sistema GAN
> (retail Fast Shop), rodando em AIX com banco Oracle. Não existe DDL centralizado — a estrutura
> abaixo foi inferida a partir do uso real (`ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, SQL embutido via
> `Query()`/`TCQuery`). Campos confirmados pelo arquivo consolidado de análises técnicas validadas em
> produção (`docs-claude/appendix/_consolidado_analises_legadas.md`) estão marcados na coluna Fonte;
> os demais foram inferidos exclusivamente do uso no código e estão marcados `[INFERÊNCIA]`.
>
> Escopo: **ERENT, ERECOMP, EC_ERE, CARGAENTCP, EREMAT_CP, ECREBATE, ECREBPOS, ECREPOS, ECREPOSUF,
> EDIEST, EDIDISP, EDIVEN, EDIGER, EDICPG, ECADMOVSAPI, FSAPCTB**.

---

## ERENT

**Propósito de negócio:** Cabeçalho das Notas Fiscais de ENTRADA (compras, devoluções de venda,
remessas/retornos, consignações, transferências recebidas, etc.). É o equivalente, do lado de
entrada, da tabela `FRSAID` (saída/venda) — mas apesar do nome começar com "E" (de Entrada), o
prefixo real de todos os campos é **T** (histórico: "Terceiro"). Cada linha representa um documento
fiscal de entrada (remito) — nota do fornecedor recebida, devolução de cliente, remessa em retorno,
etc. — controlada pelo número de documento interno sequencial `TDOCINT` ("remito").

**Prefixo de campos:** `T`

**Chave de consulta / índice principal:**
- Ordem 1 (a mais usada para navegação por documento): `TEMP + TFIL + TTIPDOC + TDOCINT` (chave de
  negócio primária do documento de entrada) — confirmada em `_consolidado_analises_legadas.md`.
- Ordem 2: chave alternativa usada em `DbSeek` a partir de filial+número+série de nota de devolução
  (`bi_relatorio_coleta.prg`, `bi_relatorio_estoque.prg`, `caixa.prg`) — provável
  `TFIL + TDOCEXT/TDOCFAT + TSERIE` `[INFERÊNCIA]`.
- Ordem 4: por data (`TDTINT`) — usada em `baixa_dv.prg`, `caixa_lib.prg`, `bi_carga_lancamentos.prg`
  para varreduras por período.
- Chave de vínculo com `ERECOMP` (itens): `STR(TEMP,1) + TFIL + STR(TDOCINT,9)`.
- Chave de vínculo com `FNF_REF.KEYDOC_ORI`: `STR(TEMP,1,0) + TFIL + STR(TDOCINT,9,0)`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TEMP | NUMBER(1) | não | Código da empresa | consolidado_analises_legadas.md |
| TFIL | CHAR(2) | não | Código da filial (da nota que está sendo devolvida/recebida) | consolidado_analises_legadas.md |
| TDOCINT | NUMBER(9) | não | Número do documento interno ("remito"), sequencial, chave de controle interno | consolidado_analises_legadas.md |
| TDTINT | DATE | sim | Data de emissão/entrada interna do documento | consolidado_analises_legadas.md |
| THRINT | CHAR(8) | sim | Hora do lançamento interno (HH:MM:SS) | consolidado_analises_legadas.md |
| TTIPDOC | CHAR(2) | não | Tipo do documento/movimento (DV, DF, RR, CG, AG, D4, D5, N2, N4, R2, R3, MD, TW, TJ, WB, TK, TO, CQ, EU, CM, C9, 6C, XD, 3T, T4, ...) — ver tabela de domínio abaixo | consolidado_analises_legadas.md |
| TDOCEXT | NUMBER(9) | sim | Número FISCAL do documento (nota do fornecedor ou nota de devolução) | consolidado_analises_legadas.md |
| TSERIE | CHAR(2) | sim | Série do documento (interna, da NF de devolução/entrada) | consolidado_analises_legadas.md |
| TDTEXT | DATE | sim | Data de emissão do documento externo (NF do fornecedor) | consolidado_analises_legadas.md |
| TDOCFAT | NUMBER(9) | sim | Número da NF de VENDA original que está sendo devolvida (referência a `FRSAID.SNUMDOC`) | consolidado_analises_legadas.md |
| TSERIE_FAT | CHAR(2) | sim | Série da NF de venda original (referência a `FRSAID.SSERIE`) | consolidado_analises_legadas.md |
| TFILFAT | CHAR(2) | sim | Filial de faturamento (filial da NF de venda original) | consolidado_analises_legadas.md |
| TNOP | CHAR(4-5) | sim | Natureza da operação / CFOP (referência a `SNOP->NOP`) | consolidado_analises_legadas.md |
| TFOR | CHAR(6-7) | sim | Código do fornecedor/cliente (referência a `SCADGER->RCOD`) — tamanho diverge entre fontes (6 ou 7) | consolidado_analises_legadas.md (divergente) |
| TMERC | NUMBER(13-16,2) | sim | Valor total de mercadorias | consolidado_analises_legadas.md |
| TICM | NUMBER(13-14,2) | sim | Valor do ICMS próprio | consolidado_analises_legadas.md |
| TBC_ICM | NUMBER(13,2) | sim | Base de cálculo do ICMS próprio | consolidado_analises_legadas.md |
| TSUBICM | NUMBER(13,2) | sim | Valor do ICMS-ST (Substituição Tributária) | consolidado_analises_legadas.md |
| TSTBC_ICM | NUMBER(13,2) | sim | Base de cálculo do ICMS-ST | consolidado_analises_legadas.md |
| TSTICM | NUMBER(13,2) | sim | Valor do ICMS-ST (usado quando regra "QIF" ligada) | consolidado_analises_legadas.md |
| TIPI | NUMBER(13-14,2) | sim | Valor do IPI | consolidado_analises_legadas.md |
| TBC_IPI | NUMBER(13,2) | sim | Base de cálculo do IPI | consolidado_analises_legadas.md |
| TIPI_IMP | NUMBER(13,2) | sim | Valor de IPI de importação | consolidado_analises_legadas.md |
| TDESPAC | NUMBER(13,2) | sim | Despesas acessórias (frete + seguro + outras) | consolidado_analises_legadas.md |
| TOUTR | NUMBER(13,2) | sim | Outras despesas | consolidado_analises_legadas.md |
| TDESC_AC | NUMBER(13,2) | sim | Valor de desconto concedido | consolidado_analises_legadas.md |
| TPIS | NUMBER(10-13,2) | sim | Valor do PIS | consolidado_analises_legadas.md |
| TCONFINS | NUMBER(10-13,2) | sim | Valor do COFINS | consolidado_analises_legadas.md |
| TDTVENC | DATE | sim | Data de vencimento do pagamento | consolidado_analises_legadas.md |
| TCCUST | CHAR(5) | sim | Centro de custo contábil | consolidado_analises_legadas.md |
| TUSER | CHAR(10) | sim | Usuário que lançou o documento | consolidado_analises_legadas.md |
| TCPGTO | CHAR(2) | sim | Condição de pagamento (referência a `TCPG_VEN->VCOD`) | consolidado_analises_legadas.md |
| TCID | NUMBER(6) | sim | Código da cidade (referência a `SCADCID->DCOD`) | consolidado_analises_legadas.md |
| TCANCEL | NUMBER(38)/lógico | sim | Indicador de cancelamento (mapeado como lógico `.T.`/`.F.` no xHarbour; `NUMBER(38)` no Oracle segundo uma das fontes) | consolidado_analises_legadas.md (divergente) |
| TSUBCOD | CHAR(1) | sim | Subcódigo contábil (A/Z/Y/R) para contabilização | consolidado_analises_legadas.md |
| TMICM | NUMBER(13,2) | sim | Memória do valor de ICMS anterior (auditoria/estorno) | consolidado_analises_legadas.md |
| TMFOR | CHAR(6) | sim | Memória do fornecedor anterior | consolidado_analises_legadas.md |
| TMNOP | CHAR(4) | sim | Memória do NOP/CFOP anterior | consolidado_analises_legadas.md |
| TOUTRASREC | NUMBER(13,2) | sim | Outras receitas | consolidado_analises_legadas.md |
| TVRBONUS | NUMBER(13,2) | sim | Valor de bônus/desconto | consolidado_analises_legadas.md |
| TEMISINT | LOGICAL | sim | `.T.` = emitida internamente | consolidado_analises_legadas.md |
| TFRET_AP | LOGICAL | sim | `.T.` = frete a pagar | consolidado_analises_legadas.md |
| TDESPSRV | NUMBER(13,2) | sim | Despesas com serviços | consolidado_analises_legadas.md |
| TREVENDA | LOGICAL | sim | `.T.` = operação de revenda | consolidado_analises_legadas.md |
| VRDIFAL | NUMBER(13,2) | sim | Valor do DIFAL (Diferencial de Alíquota) | consolidado_analises_legadas.md |
| FCP_DIFAL | NUMBER(13,2) | sim | FCP sobre o DIFAL (Fundo Combate Pobreza) | consolidado_analises_legadas.md |
| BCFCP | NUMBER(13,2) | sim | Base de cálculo do FCP | consolidado_analises_legadas.md |
| VFCP | NUMBER(13,2) | sim | Valor do FCP | consolidado_analises_legadas.md |
| BCFCPST | NUMBER(13,2) | sim | Base de cálculo do FCP-ST | consolidado_analises_legadas.md |
| VFCPST | NUMBER(13,2) | sim | Valor do FCP-ST | consolidado_analises_legadas.md |
| BCFCPSTRET | NUMBER(13,2) | sim | Base do FCP-ST retido | consolidado_analises_legadas.md |
| VFCPSTRET | NUMBER(13,2) | sim | Valor do FCP-ST retido | consolidado_analises_legadas.md |
| TREMITO_FT | NUMBER(9) | sim | Remito vinculado ao frete | consolidado_analises_legadas.md |
| TINTPRINC | NUMBER(9) | sim | Documento interno principal (usado quando `TTIPDOC` é CG/R0 referenciando AG/C0) | consolidado_analises_legadas.md |
| TDOCPRINC | NUMBER(9) | sim | Documento principal (referência cruzada em conjunto com `TINTPRINC`) | ganlib3.prg [INFERÊNCIA] |
| TFORPRINC | CHAR(7) | sim | Fornecedor principal (documentos vinculados) | ganlib3.prg [INFERÊNCIA] |
| TDVINT | CHAR/NUMBER | sim | Dígito verificador ou variante de doc. interno | ganlib3.prg [INFERÊNCIA] |
| TSERIE_NFE | CHAR(3) | sim | Série para emissão da NFe (distinta de `TSERIE` interna) | consolidado_analises_legadas.md |
| TFINNFE | CHAR(1) | sim | Finalidade da NFe: 1=Normal, 4=Devolução | consolidado_analises_legadas.md |
| TTIPOFRET | CHAR(1) | sim | Tipo de frete: 0=Emitente, 1=Destinatário, 9=Sem frete | consolidado_analises_legadas.md |
| TTRANSP | CHAR(6-7) | sim | Código da transportadora (referência a `SCADGER->RCOD`) | consolidado_analises_legadas.md |
| TCHAVE_NFE | VARCHAR2(44) | sim | Chave de acesso da NFe (44 dígitos) | consolidado_analises_legadas.md |
| CSTAT | VARCHAR2(4) | sim | Código de status de retorno da SEFAZ | consolidado_analises_legadas.md |
| TCID (dup.) | — | — | ver acima | — |
| TICM_ST | NUMBER(13,2) | sim | Valor ICMS-ST (variante de nome vista no grep bruto) | grep bruto [INFERÊNCIA] |
| TICMS_ORI | NUMBER(13,2) | sim | ICMS de origem (memória para reprocessamento) | ganlib3.prg [INFERÊNCIA] |
| TRED_BC | NUMBER(5,2) | sim | Percentual de redução de base de cálculo | ganlib3.prg [INFERÊNCIA] |
| TSTGUIA | NUMBER(13,2) | sim | Valor de guia de recolhimento ST | ganlib3.prg [INFERÊNCIA] |
| TTAB | CHAR | sim | Código de tabela de preço/tributação referenciada | ganlib3.prg [INFERÊNCIA] |
| TTIPODIF | CHAR(1) | sim | Tipo de diferencial (DIFAL) | ganlib3.prg [INFERÊNCIA] |
| TVR_ST | NUMBER(13,2) | sim | Valor de ST (variante) | ganlib3.prg [INFERÊNCIA] |
| TVRDIF | NUMBER(13,2) | sim | Valor de diferença (memória) | ganlib3.prg [INFERÊNCIA] |
| TJUR | NUMBER(13,2) | sim | Valor de juros | ganlib3.prg [INFERÊNCIA] |
| TMKTFULL | CHAR/LOGICAL | sim | Indicador de operação Marketplace Full | ganlib3.prg [INFERÊNCIA] |
| TNF_BONIF | NUMBER(9) | sim | Número da NF de bonificação vinculada | ganlib3.prg [INFERÊNCIA] |
| TFIL_BONIF | CHAR(2) | sim | Filial da NF de bonificação | ganlib3.prg [INFERÊNCIA] |
| TOBS | CHAR/MEMO | sim | Observações do documento | ganlib3.prg [INFERÊNCIA] |
| TNOP_ST | CHAR(4) | sim | CFOP específico para operação ST | ganlib3.prg [INFERÊNCIA] |
| TFLAGCTB | CHAR(1)/LOGICAL | sim | Indicador de contabilização já processada | ganlib3.prg [INFERÊNCIA] |
| TFLAGCTBLQ | CHAR(1)/LOGICAL | sim | Indicador de contabilização líquida processada | ganlib3.prg [INFERÊNCIA] |
| CUSTOFRETE | NUMBER(13,2) | sim | Custo de frete rateado no documento | ganlib3.prg [INFERÊNCIA] |
| EVRFRETCTB | NUMBER(13,2) | sim | Valor de frete para contabilização | ganlib3.prg [INFERÊNCIA] |
| ST_FRET_NF | CHAR(1) | sim | Status do frete na NF | ganlib3.prg [INFERÊNCIA] |
| DIGEST_V | VARCHAR2 | sim | Digest value da NFe (assinatura XML) | ganlib3.prg [INFERÊNCIA] |
| PROTOCOLO | VARCHAR2(15) | sim | Número de protocolo de autorização SEFAZ | ganlib3.prg [INFERÊNCIA] |
| PERIODO | CHAR/NUMBER | sim | Período de referência (fiscal/contábil) | ganlib3.prg [INFERÊNCIA] |
| TDTINC | DATE | sim | Data de inclusão do registro | ganlib3.prg [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle (chave técnica interna, não de negócio) | consolidado_analises_legadas.md |

### Tipos de documento (TTIPDOC) — domínio observado

| Código | Descrição |
|---|---|
| DV | Devolução de venda |
| DF | Devolução de faturamento |
| RR | Remessa/Retorno |
| DE | Devolução Especial |
| D4, D5 | Devoluções específicas |
| N2, N4 | Notas específicas |
| R2, R3 | Retornos específicos |
| MD | Mercadoria defeituosa |
| TW, TJ, WB, TK, TO | Transferências entre filiais |
| CG | Compra geral |
| AG | Aquisição geral |
| CQ, EU | Compra qualificada / Entrada única (BuyBack) |
| CM, C9 | Conserto/Manutenção |
| 6C, XD, 3T, T4 | Tipos específicos diversos |

### Relacionamentos
- `TEMP+TFIL+TDOCINT` → **ERECOMP** (`REEMP+REFIL+REDOCINT`) — cabeçalho 1:N itens.
- `TDOCFAT+TSERIE_FAT+TFIL` → **FRSAID** (`SNUMDOC+SSERIE+SFIL`) — nota de venda original sendo devolvida (fora do domínio, ver `01-*.md` de vendas).
- `TEMP+TFIL+TDOCINT` → **FNF_REF** (`KEYDOC_ORI`, com `ENT_SAI='E'`) — chave de referência cruzada entre nota de entrada e nota de saída original (via `CH_NFREF`/chave NFe).
- `TFOR` → **SCADGER** (`RCOD`) — cadastro de fornecedor/cliente.
- `TNOP` → **SNOP** (`NOP`) — natureza de operação/CFOP.
- `TCPGTO` → **TCPG_VEN** (`VCOD`) — condição de pagamento.
- `TCID` → **SCADCID** (`DCOD`) — cidade.
- `TEMP+TFIL+TDOCINT` → **EREMAT_CP** (`EEMP+EFIL+EREMITO`) — itens só-livro-fiscal do mesmo remito.
- `TDOCINT` (via referência calculada) → **EC_ERE** (`REDOCINT`) — dados médios/custo do mesmo remito.
- Referenciada por **FSAPCTB** (`REFERENCIA` codificada como `"NE"+TFIL+TDOCINT+TSERIE`) — fila de lançamento contábil SAP.
- `TFOR` → **CARGAENTCP** (`CODFOR`) via processo de agendamento de carga/doca (não é FK direta em `ERENT`, mas mesmo fornecedor/NF).

### Rotinas .prg relevantes
- `caixa_lib.prg` — baixa de devolução em caixa, lançamento e reversão de `ERENT`.
- `emiss_nfcompl.prg` — emissão de NF complementar/devolução, grava `ERENT`+`ERECOMP` completos.
- `corretor_nfe.prg` — corretor/reprocessador de NFe de entrada, ressincroniza `ERENT`/`ERECOMP`.
- `api-posa.prg` — API POSA, entrada simplificada de mercadorias via integração.
- `atualizabasectb.prg` — contabilização de documentos de entrada (`ERENT`→`FMOVCTB` via `FSAPCTB`).
- `bi_relatorio_estoque.prg` / `bi_relatorio_coleta.prg` / `bi_carga_lancamentos.prg` / `bi_exporta_tabelas.prg` — extrações analíticas (BI) que leem `ERENT`.
- `baixa_dv.prg` — baixa de devolução (Duplicata/Venda), navega `ERENT` por data.
- `csc_fiscal_sxef.prg` / `ganlib3.prg` / `ganlib4.prg` / `ganlib5.prg` — bibliotecas centrais com grande volume de regras fiscais de entrada.

### Observações / Inferências assumidas
- Há divergência entre as duas fontes validadas do consolidado quanto a precisão numérica exata de
  vários campos monetários (ex.: `TMERC` ora `NUMBER(13,2)` ora `NUMBER(16,2)`; `TFOR` ora `CHAR(6)`
  ora `CHAR(7)`) — provavelmente reflete migrações/ALTERs incrementais do Oracle ao longo do tempo.
  Mantidas ambas as hipóteses na tabela.
- O prefixo dos campos é **T**, não **E**, apesar do nome da tabela começar com "ER" — isso é
  citado explicitamente como armadilha ("Prefixos Inesperados") no material consolidado.
- Muitos campos de imposto (FCP/DIFAL/ICMS-ST) foram adicionados posteriormente (reforma tributária/
  Substituição Tributária, ~2019+) — nomenclatura mistura estilos `T*` antigos e `VRDIFAL`/`BCFCP`
  sem prefixo `T`, sugerindo adição via `ALTER TABLE` fora do padrão original.
- `TCANCEL` é tratado no código xHarbour como lógico (`.T./.F.`), mas uma fonte do consolidado
  registra `NUMBER(38)` no Oracle — típico de campo lógico do Harbour mapeado para `NUMBER(1)` ou
  `NUMBER(38)` (padrão Oracle p/ boolean-like) pelo driver DBFCDX→Oracle.

---

## ERECOMP

**Propósito de negócio:** Itens (linhas de produto) das notas fiscais de entrada — o "filho" de
`ERENT`. Cada linha representa um produto recebido/devolvido em um documento de entrada, com seus
valores fiscais individuais (ICMS, ICMS-ST, IPI, PIS/COFINS, frete rateado, etc.), incluindo os
campos mais recentes de Reforma Tributária (IBS/CBS).

**Prefixo de campos:** `RE`

**Chave de consulta / índice principal:** `REEMP + REFIL + REDOCINT` (+ `RECOD` para item específico)
— `STR(REEMP,1) + REFIL + STR(REDOCINT,9)` é a chave usada para navegar todos os itens de um
documento (`DbSetOrder(1)`); ao posicionar em item específico, a chave é
`STR(TEMP,1) + TFIL + STR(TDOCINT,9) + RECOD`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REEMP | NUMBER(1) | não | Código empresa | consolidado_analises_legadas.md |
| REFIL | CHAR(2) | não | Código filial | consolidado_analises_legadas.md |
| REDOCINT | NUMBER(9) | não | Número documento interno (= `ERENT.TDOCINT`) | consolidado_analises_legadas.md |
| RECOD | CHAR(13-14) | não | Código do produto (referência a `ECADMAT->MCOD`) | consolidado_analises_legadas.md (divergente 13/14) |
| RECODORIG | CHAR(13) | sim | Código original do produto (antes de conversão/troca de SKU) | consolidado_analises_legadas.md |
| RECODTRIB | CHAR(13) | sim | Código do produto para fins de tributação (pode diferir de `RECOD`) | grep bruto [INFERÊNCIA] |
| RECODBENEF | CHAR(13) | sim | Código de produto beneficiado (regime especial) | grep bruto [INFERÊNCIA] |
| REQTE | NUMBER(9,2) ou (11,4) | sim | Quantidade do item | consolidado_analises_legadas.md (divergente) |
| REUNIT | NUMBER(12,4) ou (13,2) | sim | Valor unitário | consolidado_analises_legadas.md (divergente) |
| RENOP | CHAR(4) | sim | CFOP específico do item | consolidado_analises_legadas.md |
| REC_ICM | NUMBER(10-13,2) | sim | Valor de ICMS do item | consolidado_analises_legadas.md |
| REBCICM | NUMBER(16,2) | sim | Base de cálculo do ICMS | consolidado_analises_legadas.md |
| REAL_ICM | NUMBER(5,2) | sim | Alíquota de ICMS aplicada | consolidado_analises_legadas.md |
| REC_ICMST | NUMBER(13,2) | sim | Valor de ICMS-ST do item | consolidado_analises_legadas.md |
| REBCICMST | NUMBER(13,2) | sim | Base de cálculo do ICMS-ST | consolidado_analises_legadas.md |
| REBCICMSF | NUMBER(13,2) | sim | Base de cálculo ICMS "fora" (provável base para revenda/ST diferido) | ganlib3.prg [INFERÊNCIA] |
| RESTAL_ICM | NUMBER(13,2) | sim | Estorno de alíquota de ICMS | consolidado_analises_legadas.md |
| REC_IPI | NUMBER(10,2) | sim | Valor de IPI do item | consolidado_analises_legadas.md |
| REAL_IPI | NUMBER(5,2) | sim | Alíquota de IPI | consolidado_analises_legadas.md |
| RAL_IPISEN | NUMBER(5,2) | sim | Alíquota de IPI isento/suspenso | ganlib3.prg [INFERÊNCIA] |
| RBC_IPISEN | NUMBER(13,2) | sim | Base de IPI isento/suspenso | ganlib3.prg [INFERÊNCIA] |
| RVL_IPISEN | NUMBER(13,2) | sim | Valor de IPI isento/suspenso | ganlib3.prg [INFERÊNCIA] |
| REFT | NUMBER(10-13,2) | sim | Valor de frete rateado ao item (uma fonte descreve como "Valor PIS", provável erro de digitação no consolidado — confirmado pelo grep como Frete/Freight) | consolidado_analises_legadas.md (ambíguo) |
| REFTC | NUMBER(10,2) | sim | Valor de COFINS (segundo consolidado; possivelmente relacionado a frete complementar) | consolidado_analises_legadas.md |
| REAL_DESC | NUMBER(13,2) | sim | Desconto do item | consolidado_analises_legadas.md |
| REC_DES | NUMBER(13,2) | sim | Valor de desconto (variante) | grep bruto [INFERÊNCIA] |
| REVR_PIS | NUMBER(13,2) | sim | Valor de PIS do item | consolidado_analises_legadas.md |
| REPIS | NUMBER(5,2) | sim | Alíquota de PIS | consolidado_analises_legadas.md |
| REBC_PIS | NUMBER(13,2) | sim | Base de cálculo do PIS | grep bruto [INFERÊNCIA] |
| RECST_PIS | CHAR(2-3) | sim | CST do PIS | grep bruto [INFERÊNCIA] |
| REVR_COF | NUMBER(13,2) | sim | Valor de COFINS do item | consolidado_analises_legadas.md |
| RCONFINS | NUMBER(5,2) | sim | Alíquota de COFINS | consolidado_analises_legadas.md |
| REBC_COF | NUMBER(13,2) | sim | Base de cálculo do COFINS | grep bruto [INFERÊNCIA] |
| RECST_COF | CHAR(2-3) | sim | CST do COFINS | grep bruto [INFERÊNCIA] |
| RECST_IPI | CHAR(2-3) | sim | CST/CENQ do IPI | grep bruto [INFERÊNCIA] |
| REMEDMOVEL | NUMBER(13,2) | sim | Custo médio móvel do produto no momento da entrada | consolidado_analises_legadas.md |
| RENC_UNIT | NUMBER(13,2) | sim | Encargo unitário (rateio de despesas) | consolidado_analises_legadas.md |
| REDTENTR | DATE | sim | Data de entrada do item | consolidado_analises_legadas.md |
| REUF | CHAR(2) | sim | UF de origem da mercadoria | consolidado_analises_legadas.md |
| RESTGUIA | NUMBER(13,2) | sim | Estorno de guia (ICMS-ST recolhido em guia própria) | consolidado_analises_legadas.md |
| RICMS_RE | NUMBER(13,2) | sim | ICMS retido em entrada anterior | consolidado_analises_legadas.md |
| RICMSST_RE | NUMBER(13,2) | sim | ICMS-ST retido em entrada anterior | consolidado_analises_legadas.md |
| RICMSST_RV | NUMBER(13,2) | sim | ICMS-ST para revenda | consolidado_analises_legadas.md |
| REAN_VRST | NUMBER(13,2) | sim | Valor de ST antecipado | consolidado_analises_legadas.md |
| REDICM_ST | NUMBER(13,2) | sim | Diferencial de ICMS-ST | grep bruto [INFERÊNCIA] |
| REALIQ_ST | NUMBER(5,2) | sim | Alíquota de ST | grep bruto [INFERÊNCIA] |
| REMARG_ST | NUMBER(5,2) | sim | Margem (MVA) de ST aplicada | grep bruto [INFERÊNCIA] |
| REPB_VRICM / REPB_VRST | NUMBER(13,2) | sim | Valores de ICMS/ST "PB" (provável referência a pauta/protocolo de preço-base) | grep bruto [INFERÊNCIA] |
| PB_ALST / PB_BCST / PB_MVAST / PB_RBCST / PB_VRST | NUMBER | sim | Conjunto de campos "PB" (Pauta Base?) de ST: alíquota, base, MVA, base reduzida, valor | grep bruto [INFERÊNCIA] |
| CP_VEDA_PB / ICM_VEDAPB | NUMBER/LOGICAL | sim | Indicador/valor de vedação de crédito PB | grep bruto [INFERÊNCIA] |
| CR_ICMS_PB / CRPRESICMS | NUMBER(13,2) | sim | Crédito presumido de ICMS | grep bruto [INFERÊNCIA] |
| CRED_ICMS / CRED_ICMST / CRED_BCST | NUMBER(13,2) | sim | Créditos apurados de ICMS / ICMS-ST / base do crédito ST | consolidado_analises_legadas.md + grep |
| VRDIFAL / FCP_DIFAL | NUMBER(13,2) | sim | DIFAL e FCP do DIFAL no item | consolidado_analises_legadas.md |
| BCFCP / BCFCPST / BCFCPSTRET | NUMBER(13,2) | sim | Bases de FCP / FCP-ST / FCP-ST retido | grep bruto [INFERÊNCIA] |
| VFCP / VFCPST / VFCPSTRET / PFCP / PFCPST / PFCPSTRET | NUMBER | sim | Valores e percentuais de FCP/FCP-ST/FCP-ST retido | grep bruto [INFERÊNCIA] |
| VRFEEF / BCFEEF / FEEFLIGADO | NUMBER/LOGICAL | sim | Fundo Estadual de Equilíbrio Fiscal (FEEF/FECOP-RJ) — valor, base, indicador de vigência | grep bruto [INFERÊNCIA] |
| VRFECOP_AT | NUMBER(13,2) | sim | Valor de FECOP atualizado | grep bruto [INFERÊNCIA] |
| ICMS_DESON | NUMBER(13,2) | sim | ICMS desonerado | grep bruto [INFERÊNCIA] |
| ICMS_ENT / ICMS_GAR1 / ICMS_GAR2 | NUMBER(13,2) | sim | ICMS de entrada / valores de garantia (contingência/reserva ICMS) | grep bruto [INFERÊNCIA] |
| VR_ICMSORI / AL_ICMSORI / BCICMSTORI / VRICMSTORI | NUMBER | sim | Valores e alíquota de ICMS/ICMS-ST "origem" (memória para reprocessamento fiscal) | grep bruto [INFERÊNCIA] |
| VD_PICM_ES / VD_VICM_ES / VDIFICMPVD | NUMBER | sim | Percentual/valor de ICMS "ES" (espírito santo? ou "estimado") e diferença ICMS PVD | grep bruto [INFERÊNCIA] |
| VICMENTRES | NUMBER(13,2) | sim | ICMS de entrada retido/reservado | grep bruto [INFERÊNCIA] |
| VR_CARGALI | NUMBER(13,2) | sim | Valor de carga líquida (base tributária simplificada) | grep bruto [INFERÊNCIA] |
| P_BCUFDEST, P_PFCPUFDE, P_PICMPART, P_PICMSINT, P_PICMSUFD, P_VFCPUFDE, P_VICMSUFD, P_VICMSUFR | NUMBER | sim | Conjunto completo de campos do DIFAL EC 87/2015 (partilha entre UF origem/destino): base, percentual FCP UF destino, partilha ICMS, ICMS interno, ICMS UF destino, valor FCP/ICMS UF destino/remetente | grep bruto [INFERÊNCIA] |
| RICMS_RE / RICMSST_RE / RICMSST_RV | NUMBER(13,2) | sim | (ver acima) | consolidado_analises_legadas.md |
| REALIQ_ST | NUMBER(5,2) | sim | (ver acima) | — |
| IBSCBS_BC, IBSCBS_CLA, IBSCBS_CST, IBSMU_ALQE, IBSMU_ALQP, IBSMU_PRED, IBSMU_VAL, IBSUF_ALQE, IBSUF_ALQP, IBSUF_PRED, IBSUF_VAL, CBS_ALQE, CBS_ALQP, CBS_PRED, CBS_VAL | NUMBER/CHAR | sim | Campos da Reforma Tributária (IBS Municipal/Estadual e CBS): base de cálculo, classificação tributária, CST, alíquotas efetiva/padrão e valores — adição recente ao layout, ainda em transição (2026) | grep bruto [INFERÊNCIA] |
| REDESPSRV | NUMBER(13,2) | sim | Despesas de serviço rateadas ao item | grep bruto [INFERÊNCIA] |
| REMC_ICM | NUMBER(13,2) | sim | Memória de ICMS do item (reprocessamento) | grep bruto [INFERÊNCIA] |
| REMICM | NUMBER(13,2) | sim | ICMS memória (variante) | grep bruto [INFERÊNCIA] |
| REMMQTE / REMMSST | NUMBER | sim | Quantidade/valor de memória (médias móveis / ST) | grep bruto [INFERÊNCIA] |
| REOC / REOC_DM / REOC_ICM / REOC_IPI / REOCFL / REOCSEQ / REOCUN | diversos | sim | Grupo de campos "Ocorrência" (ex.: `REOC_DM` = Ocorrência do Demonstrativo de ICMS-ST) — usados em conciliação fiscal | consolidado_analises_legadas.md (REOC_DM) + grep |
| REOPER | CHAR | sim | Tipo de operação do item | grep bruto [INFERÊNCIA] |
| REORDER | NUMBER | sim | Ordem/sequência de exibição do item | grep bruto [INFERÊNCIA] |
| RERED_BC | NUMBER(5,2) | sim | Percentual de redução de base | grep bruto [INFERÊNCIA] |
| RESANGRIA | NUMBER(13,2) | sim | Valor de "sangria" (ajuste/estorno) | grep bruto [INFERÊNCIA] |
| RETIP | CHAR | sim | Tipo do item (classificação interna) | grep bruto [INFERÊNCIA] |
| REVBENEF | NUMBER(13,2) | sim | Valor de benefício fiscal aplicado | grep bruto [INFERÊNCIA] |
| REVR_ICMSF | NUMBER(13,2) | sim | Valor de ICMS "fora" | grep bruto [INFERÊNCIA] |
| RPICMSEFET / RPISCOENT / RREDBCEFET / RVICMSEFET / PISCOENT | NUMBER | sim | Percentual/valor efetivo de ICMS e PIS/COFINS na entrada (usados em cálculo de crédito efetivo pós-ST) | grep bruto [INFERÊNCIA] |
| RSCOD / RSQTE / RSUNIT | CHAR/NUMBER | sim | Código, quantidade e valor unitário "S" (possível referência cruzada a item de saída/`FRSCOMP`) | grep bruto [INFERÊNCIA] |
| RECCOD / RECQTE | CHAR/NUMBER | sim | Código e quantidade "EC" (possível vínculo com `EC_ERE`) | grep bruto [INFERÊNCIA] |
| RELIN | NUMBER | sim | Número da linha do item no documento | grep bruto [INFERÊNCIA] |
| REPROD | CHAR | sim | Descrição/código auxiliar de produto | grep bruto [INFERÊNCIA] |
| TFOR | CHAR(6-7) | sim | Fornecedor (referência denormalizada de `ERENT.TFOR`, presente também em `ERECOMP` em alguns fluxos de relatório) | grep bruto [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | consolidado_analises_legadas.md |

### Relacionamentos
- `REEMP+REFIL+REDOCINT` → **ERENT** (`TEMP+TFIL+TDOCINT`) — item pertence ao documento de entrada.
- `RECOD` → **ECADMAT** (`MCOD`) — cadastro de produto.
- `RECOD/REUF` → **ECREPOSUF** (`RUCOD+RUF+RUFIL`) — custo de reposição do produto por UF.
- `RECOD` → **EC_ERE** (`RECOD`, ordem 1) — dados médios/custo do item por filial.
- `RECOD` → **ERECOMP** (auto-referência via `RECODORIG`/`RECODTRIB` para produtos substitutos/tributários).

### Rotinas .prg relevantes
- `emiss_nfcompl.prg` / `emiss_nfcompl_new.prg` — emissão de nota complementar/devolução, grava itens.
- `corretor_nfe.prg` — corretor de NFe, ressincroniza itens `ERECOMP` a partir de `ERENT`.
- `cor_media.prg` / `cor_media2016.prg` — correção/cálculo de custo médio móvel a partir dos itens de entrada.
- `canc_dev.prg` / `cancela_orm.prg` / `cancelacartao.prg` — cancelamento de devolução, navega itens por chave.
- `csc_fiscal_sxef.prg` — conciliação fiscal SPED/SXEF, cruza `ERENT`+`ERECOMP`.
- `rcusto.prg` / `rcusto_prepara.prg` / `rcusto_simpl.prg` — cálculo de custo de reposição, consome itens de entrada.
- `ganlib3.prg`, `ganlib4.prg`, `ganlib5.prg` — bibliotecas centrais com a maior concentração de regras fiscais sobre `ERECOMP`.

### Observações / Inferências assumidas
- O layout de `ERECOMP` é o mais extenso do domínio (mais de 130 campos distintos observados),
  refletindo décadas de acréscimos de regras tributárias estaduais (ICMS-ST, DIFAL/FCP, FEEF/FECOP,
  crédito presumido, "PB"/pauta) e, mais recentemente, campos da Reforma Tributária (IBS/CBS).
  Muitos campos de nome semelhante (`REFT`/`REFTC`, `REC_ICM`/`REMC_ICM`, `RICMS_RE`/`RICMSST_RE`)
  não puderam ser diferenciados com certeza apenas pelo uso — recomenda-se validar via `DbStruct()`
  em ambiente de homologação antes de reescrever regras de negócio críticas.
- Os campos de grupo "PB" (pauta base) e "S"/"REC..." não têm documentação prévia no consolidado;
  a interpretação de negócio é inferida do contexto de uso em `rcusto*.prg`/`rpreco*.prg` (módulo de
  precificação/custo).

---

## EC_ERE

**Propósito de negócio:** Tabela auxiliar de apuração de **custo médio/reposição por filial** a
partir dos itens de entrada — nome "EC_ERE" sugere "Estatística/Cálculo de Custo — Entrada". Usada
pelos módulos `RCUSTO` (cálculo de custo) e `RPRECO` (cálculo de preço) para consolidar, por
produto e filial, o histórico de valores fiscais de entrada (ICMS, ICMS-ST, IPI, PIS/COFINS, frete,
custo médio) usados na apuração de custo de reposição. Foi migrada de DBF local para Oracle em
2021 (RFS36907), replicada por UF/filial via `rcusto_ec_ere.prg`.

**Prefixo de campos:** `RE` (compartilha nomenclatura de campo com `ERECOMP`, mas é uma tabela
distinta com granularidade de custo/filial).

**Chave de consulta / índice principal:**
- Ordem 1: `RECOD` (produto) — usada em `rot_medmovel.prg`, `rpreco*.prg`, `rpreco_prepara.prg`.
- Ordem 2: `REFIL` (filial) — usada em `rcusto_ec_ere.prg` para replicação por filial.
- Ordem 3: chave combinada "Custo por Filial" (produto+filial) — usada extensivamente em `rcusto.prg`/`rcusto_simpl.prg`/`rpreco.prg` (RFS37004).
- Ordem 4: chave adicional não identificada com precisão `[INFERÊNCIA]`.
- Chave de vínculo com `ERENT`/`ERECOMP`: `STR(REEMP,1)+REFIL+STR(REDOCINT,9)` (comentário em `gan_supply.prg`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REEMP | NUMBER(1) | não | Empresa | grep bruto [INFERÊNCIA] |
| REFIL | CHAR(2) | não | Filial | grep bruto [INFERÊNCIA] |
| REDOCINT | NUMBER(9) | sim | Documento interno de origem (remito) | grep bruto [INFERÊNCIA] |
| RECOD | CHAR(13) | não | Código do produto | grep bruto [INFERÊNCIA] |
| RECODTRIB | CHAR(13) | sim | Código do produto para tributação | grep bruto [INFERÊNCIA] |
| REUF | CHAR(2) | sim | UF associada ao registro de custo | grep bruto [INFERÊNCIA] |
| REQTE | NUMBER(11,4) | sim | Quantidade | grep bruto [INFERÊNCIA] |
| REUNIT | NUMBER(13,2) | sim | Valor unitário | grep bruto [INFERÊNCIA] |
| REDTENTR | DATE | sim | Data de entrada de referência | grep bruto [INFERÊNCIA] |
| REFT | NUMBER(13,2) | sim | Valor de frete | grep bruto [INFERÊNCIA] |
| REPIS / RCONFINS | NUMBER(5,2) | sim | Alíquotas de PIS/COFINS | grep bruto [INFERÊNCIA] |
| REVR_PIS / REVR_COF | NUMBER(13,2) | sim | Valores de PIS/COFINS | grep bruto [INFERÊNCIA] |
| REAL_ICM / REAL_IPI | NUMBER(5,2) | sim | Alíquotas de ICMS/IPI | grep bruto [INFERÊNCIA] |
| REC_ICM / REC_ICMST / REC_IPI | NUMBER(13,2) | sim | Valores de ICMS/ICMS-ST/IPI | grep bruto [INFERÊNCIA] |
| REBCICMST | NUMBER(13,2) | sim | Base de cálculo do ICMS-ST | grep bruto [INFERÊNCIA] |
| RESTAL_ICM | NUMBER(13,2) | sim | Estorno de alíquota ICMS | grep bruto [INFERÊNCIA] |
| REMICM | NUMBER(13,2) | sim | ICMS memória | grep bruto [INFERÊNCIA] |
| REOC / REOC_ICM / REOC_IPI / REOCFL / REOCSEQ | diversos | sim | Grupo "ocorrência" (mesmo padrão de `ERECOMP`) | grep bruto [INFERÊNCIA] |
| REOPER | CHAR | sim | Tipo de operação | grep bruto [INFERÊNCIA] |
| REPB_VRICM / REPB_VRST | NUMBER(13,2) | sim | Valores "PB" de ICMS/ST | grep bruto [INFERÊNCIA] |
| RETIP | CHAR | sim | Tipo de registro | grep bruto [INFERÊNCIA] |
| CRPRESICMS / CR_ICMS_PB | NUMBER(13,2) | sim | Crédito presumido de ICMS | grep bruto [INFERÊNCIA] |
| ICM_VEDAPB / CP_VEDA_PB | NUMBER/LOGICAL | sim | Vedação de crédito PB | grep bruto [INFERÊNCIA] |
| AL_ICMSORI | NUMBER(5,2) | sim | Alíquota de ICMS origem | grep bruto [INFERÊNCIA] |
| VD_PICM_ES | NUMBER | sim | Percentual ICMS "ES" | grep bruto [INFERÊNCIA] |
| VR_CARGALI | NUMBER(13,2) | sim | Valor de carga líquida | grep bruto [INFERÊNCIA] |
| VRFEEF / FEEFLIGADO | NUMBER/LOGICAL | sim | Valor e indicador de FEEF | grep bruto [INFERÊNCIA] |
| REAL_DESC | NUMBER(13,2) | sim | Desconto | grep bruto [INFERÊNCIA] |

### Relacionamentos
- `RECOD` → **ECADMAT** (`MCOD`) — produto.
- `REFIL+RECOD` → **ECREPOSUF** (`RUCOD+RUFIL`) — usado em conjunto no cálculo de custo por filial (`rcusto_prepara.prg` linha ~1152).
- `REEMP+REFIL+REDOCINT` → **ERENT** (`TEMP+TFIL+TDOCINT`) — origem do lançamento.
- `RECOD` → **ERECOMP** (`RECOD`) — item de entrada correspondente (`rot_medmovel.prg`).

### Rotinas .prg relevantes
- `rcusto.prg` / `rcusto_simpl.prg` — motor de cálculo de custo, maior consumidor de `EC_ERE`.
- `rcusto_ec_ere.prg` — rotina de migração/replicação DBF→Oracle por filial.
- `rpreco.prg` / `rpreco_simpl.prg` / `rpreco_prepara.prg` — cálculo de preço de venda com base no custo.
- `rot_medmovel.prg` — rotina de custo médio móvel.
- `consulta_entrada.prg` — consulta de notas de entrada, cruza com `EC_ERE`.
- `csc_fiscal_sxef.prg` / `extracao_robo.prg` — extrações/conciliação fiscal.

### Observações / Inferências assumidas
- Nenhuma referência a `EC_ERE` foi encontrada no arquivo consolidado de análises — toda a estrutura
  aqui é `[INFERÊNCIA]` a partir do grep de campos e do contexto de uso em `rcusto*.prg`.
- O comentário em `rcusto_ec_ere.prg` ("Migração da EC_ERE em DBF para a tabela em Oracle em várias
  instâncias") confirma que, apesar do nome parecer de tabela temporária, é uma tabela Oracle
  persistente, replicada por filial/UF (parâmetro `cUF`), não uma tabela temporária de sessão.
- Muitos nomes de campo colidem com os de `ERECOMP` (mesmo prefixo `RE`), o que sugere que `EC_ERE`
  foi originalmente uma cópia/extrato estrutural de `ERECOMP` para fins de cálculo de custo,
  possivelmente criada via `COPY STRUCTURE`.

---

## CARGAENTCP

**Propósito de negócio:** Controle de **agendamento/recebimento de cargas de compras na doca**
("Carga de Entrada — CP" = Compras). Registra a nota fiscal esperada/agendada para recebimento por
carga (`CARGA`), filial e data, permitindo à rotina de recepção física (`cargaent()` em `gan_1.prg`)
conferir mercadoria contra a nota do fornecedor antes de gerar o remito em `ERENT`. É consultada em
conjunto com `ENTLIB` (biblioteca de entrada, fora do escopo) via CNPJ+número da nota.

**Prefixo de campos:** nenhum prefixo — nomes de campo "soltos" (`carga`, `cnpj`, `codfor`, `data`,
`dtemissao`, `efetiva`, `filial`, `nota`, `seqnf`), típico de tabela de controle operacional/menor
porte, não de tabela fiscal com convenção de prefixo.

**Chave de consulta / índice principal:** Ordem 3: `CARGA + DATA + FILIAL` (`Str(nCarga,6)+DtoS(Date())+ffir`), usada em `gan_1.prg` para localizar e excluir registros de uma carga do dia.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CARGA | NUMBER(6) | não | Número identificador da carga/agendamento de recebimento | gan_1.prg [INFERÊNCIA] |
| FILIAL | CHAR(2) | não | Filial de recebimento | gan_1.prg [INFERÊNCIA] |
| DATA | DATE | não | Data prevista/processada da carga | gan_1.prg [INFERÊNCIA] |
| CODFOR | CHAR(6-7) | sim | Código do fornecedor (referência a `SCADGER->RCOD`) | gan_1.prg [INFERÊNCIA] |
| CNPJ | CHAR(14-18) | sim | CNPJ do fornecedor emitente da nota | gan_1.prg [INFERÊNCIA] |
| NOTA | CHAR/NUMBER | sim | Número da nota fiscal do fornecedor aguardada | gan_1.prg [INFERÊNCIA] |
| SEQNF | NUMBER | sim | Sequência/linha da nota dentro da carga | gan_1.prg [INFERÊNCIA] |
| DTEMISSAO | DATE | sim | Data de emissão da nota fiscal do fornecedor | gan_1.prg [INFERÊNCIA] |
| EFETIVA | LOGICAL/DATE | sim | Indicador (ou data) de efetivação do recebimento | gan_1.prg [INFERÊNCIA] |

### Relacionamentos
- `CODFOR` → **SCADGER** (`RCOD`) — fornecedor.
- `CNPJ + NOTA` → **ENTLIB** (fora do domínio; biblioteca de controle de entrada) — usada para
  localizar o item físico já conferido antes de gerar `ERENT`.
- `CARGA + FILIAL + DATA` → precede logicamente a criação de registros em **ERENT** (o remito é
  gerado após a conferência da carga agendada), mas não há FK direta observada no código.

### Rotinas .prg relevantes
- `gan_1.prg` (`function cargaent()`) — única rotina fonte identificada com lógica completa sobre `cargaentcp` (agendamento, conferência e baixa de carga).

### Observações / Inferências assumidas
- Uso bastante restrito no código-fonte (apenas 8 arquivos referenciam o alias, concentrados em
  `gan_1.prg`) — sugere módulo de nicho (agendamento de doca) pouco alterado ao longo do tempo.
- Nenhum campo de valor monetário foi encontrado — a tabela parece ser puramente de controle
  logístico/agenda, não fiscal.
- Nomes de tipo e tamanho são estimativas de senso comum (ex.: `CNPJ CHAR(14)` sem máscara,
  `CODFOR` alinhado ao padrão de 6-7 caracteres visto em `ERENT.TFOR`) — não confirmados por DDL.

---

## EREMAT_CP

**Propósito de negócio:** Registro de itens de entrada que devem constar **apenas nos livros
fiscais** (escrituração), sem gerar movimento físico de estoque — comentário explícito no código:
*"Se for entrada somente livros fiscais então grava o item na tabela EREMAT_CP"*. É uma tabela
"espelho" de itens de `ERECOMP`/`ERENT` usada quando o documento de entrada tem finalidade
puramente fiscal/contábil (ex.: nota complementar de imposto, ajuste de livro fiscal sem
movimentação de mercadoria).

**Prefixo de campos:** `E`

**Chave de consulta / índice principal:** `EEMP + EFIL + EREMITO` — `Str(nEmp,1)+cFil+Str(nRemito,9)` (ordem 1), espelhando a chave de `ERENT` (`TEMP+TFIL+TDOCINT`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EEMP | NUMBER(1) | não | Empresa | ganlib5.prg [INFERÊNCIA] |
| EFIL | CHAR(2) | não | Filial | ganlib5.prg [INFERÊNCIA] |
| EREMITO | NUMBER(9) | não | Número do remito (= `ERENT.TDOCINT`) | ganlib5.prg [INFERÊNCIA] |
| EITEM | NUMBER | sim | Número/sequência do item dentro do remito | grep bruto [INFERÊNCIA] |
| EID_MAT | CHAR(13) | sim | Código do produto (id material) | grep bruto [INFERÊNCIA] |
| EQTE | NUMBER(11,4) | sim | Quantidade do item | grep bruto [INFERÊNCIA] |
| EVL_UNIT | NUMBER(13,4) | sim | Valor unitário | grep bruto [INFERÊNCIA] |
| ENOP | CHAR(4) | sim | CFOP do item | grep bruto [INFERÊNCIA] |
| EORIG_ICMS | CHAR(1) | sim | Origem da mercadoria para fins de ICMS (tabela CST origem) | grep bruto [INFERÊNCIA] |
| EALIQ_ICMS / EALIQ_IPI / EALIQ_ST | NUMBER(5,2) | sim | Alíquotas de ICMS/IPI/ST | grep bruto [INFERÊNCIA] |
| EBC_ICMS / EBC_IPI / EBC_PIS / EBC_COF | NUMBER(13,2) | sim | Bases de cálculo ICMS/IPI/PIS/COFINS | grep bruto [INFERÊNCIA] |
| EBCICMST | NUMBER(13,2) | sim | Base de cálculo ICMS-ST | grep bruto [INFERÊNCIA] |
| EC_ICMST | NUMBER(13,2) | sim | Valor de ICMS-ST | grep bruto [INFERÊNCIA] |
| EC_DES | NUMBER(13,2) | sim | Valor de desconto | grep bruto [INFERÊNCIA] |
| ECST_ICMS / ECST_PIS / ECST_COF | CHAR(2-3) | sim | CST de ICMS/PIS/COFINS | grep bruto [INFERÊNCIA] |
| ECONFINS / EPIS | NUMBER(5,2) | sim | Alíquotas de COFINS/PIS | grep bruto [INFERÊNCIA] |
| EPISCOENT | NUMBER(13,2) | sim | PIS/COFINS "co-entrada" (crédito na entrada) | grep bruto [INFERÊNCIA] |
| EVL_FRETE / SEGURO / OUTROS | NUMBER(13,2) | sim | Valores rateados de frete, seguro e outras despesas | grep bruto [INFERÊNCIA] |
| EVL_ICMS / EVL_IPI | NUMBER(13,2) | sim | Valores de ICMS/IPI | grep bruto [INFERÊNCIA] |
| EVR_PIS / EVR_COF | NUMBER(13,2) | sim | Valores de PIS/COFINS | grep bruto [INFERÊNCIA] |
| FECP / FECP_ST | NUMBER(13,2) | sim | Valores de FECOP / FECOP-ST | grep bruto [INFERÊNCIA] |
| CRED_ICM | NUMBER(13,2) | sim | Crédito de ICMS apurado | grep bruto [INFERÊNCIA] |
| REBCICMST / REMARG_ST / REQTE | diversos | sim | Campos de nomenclatura `RE*` reaproveitados (possível herança de cópia de estrutura de `ERECOMP`) | grep bruto [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto [INFERÊNCIA] |

### Relacionamentos
- `EEMP+EFIL+EREMITO` → **ERENT** (`TEMP+TFIL+TDOCINT`) — mesmo documento de entrada, itens só-livro-fiscal.
- `EID_MAT` → **ECADMAT** (`MCOD`) — produto.

### Rotinas .prg relevantes
- `ext_ent_sai.prg` / `ext_ent_sai_2.prg` — extração de movimentos de entrada/saída, checam `IsTableOracle("eremat_cp")` e leem itens.
- `extracao_robo.prg` / `extr_nf_es_filiais.prg` — robôs de extração fiscal (SPED/EFD) que consolidam `ERECOMP` + `EREMAT_CP`.
- `emiss_nfcompl_new.prg` — emissão de NF complementar, decide se o item vai para `ERECOMP` ou `EREMAT_CP`.
- `ganlib5.prg` — biblioteca central com a rotina que grava condicionalmente em `EREMAT_CP` (linha ~12082+).

### Observações / Inferências assumidas
- Não há menção a `EREMAT_CP` no arquivo consolidado; toda a estrutura é `[INFERÊNCIA]`.
- A lista de campos observada mistura convenção `E*` (própria da tabela) com campos `RE*`
  (`REBCICMST`, `REMARG_ST`, `REQTE`) — reforça a hipótese de que a tabela foi criada por cópia
  estrutural parcial de `ERECOMP`/`EC_ERE`, mantendo alguns nomes originais.
- Como a tabela só recebe itens de **finalidade exclusivamente fiscal** (sem baixa de estoque), é
  importante que qualquer reescrita preserve essa regra de negócio — do contrário, itens fiscais-only
  poderiam indevidamente gerar movimento de estoque se forem tratados como `ERECOMP` comuns.

---

## ECREBATE

**Propósito de negócio:** Cabeçalho de **rebate de fornecedor** — valores a receber/compensar de
fornecedores por acordos comerciais (verba, bonificação, redução de custo retroativa), vinculados a
um produto e sequência (`BSEQ`, ficha de rebate). É a origem dos lançamentos de rebate que geram
nota de débito contra o fornecedor ou depósito bancário/dedução em duplicata, processados por
`cpmail.prg` e `gan_23f.prg` (módulo de rebate/premium seller).

**Prefixo de campos:** `B` (cabeçalho de rebate) e `M` (dados do produto/material embutidos na
mesma linha).

**Chave de consulta / índice principal:** `BNFOR` (fornecedor) para varredura de rebates de um
fornecedor (`DbSeek(ecrebate->bnfor)`); `BCOD` (produto) para consulta cruzada com cadastro de
material; `BSEQ` é o identificador único da "ficha" de rebate, referenciado por `ECREBPOS.EFICHAREB`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| BSEQ | NUMBER(6) | não | Número sequencial da ficha de rebate (`strzero(ecrebate->bseq,6)`) | gan_23f.prg [INFERÊNCIA] |
| BNFOR | CHAR(6-7) | sim | Código do fornecedor (referência a `SCADGER->RCOD`) | gan_23f.prg [INFERÊNCIA] |
| BCOD | CHAR(13) | sim | Código do produto associado ao rebate | gan_23f.prg [INFERÊNCIA] |
| BFOR | CHAR(6-7) | sim | Fornecedor alternativo/variante (`bfor` vs `bnfor`) | grep bruto [INFERÊNCIA] |
| BTIP | CHAR(1) | sim | Tipo de rebate — valores observados: `M` (manual?) e `R` | gan_23f.prg [INFERÊNCIA] |
| BTIPO_POS | CHAR(1) | sim | Tipo de posicionamento — valor observado `D` (Depósito) | gan_23f.prg [INFERÊNCIA] |
| BFORM | CHAR(1) | sim | Forma de aplicação do rebate: `D`=Depósito, `A`=Aplicável na duplicata, `P`=Produto no pedido, `N`=NF de Serviço | gan_23f.prg |
| BQTE / BQTEFIS / BQTETRANS | NUMBER(9,2) | sim | Quantidade referencial / quantidade fiscal / quantidade em trânsito | gan_23f.prg [INFERÊNCIA] |
| BUNIT / BUNITBASE | NUMBER(13,2) | sim | Valor unitário líquido / valor unitário base | gan_23f.prg [INFERÊNCIA] |
| BVBUNRE | NUMBER(13,2) | sim | Valor unitário bruto de rebate (`bvbunre * bqte` = valor total da nota de débito) | gan_23f.prg |
| BVRTOT | NUMBER(13,2) | sim | Valor total do rebate | cpmail.prg [INFERÊNCIA] |
| BICM / BIPI | NUMBER(13,2) | sim | Valores de ICMS/IPI embutidos no rebate | grep bruto [INFERÊNCIA] |
| BPISCOF | NUMBER(5,2) | sim | Alíquota combinada PIS/COFINS aplicada ao rebate | gan_23f.prg |
| BAPL / BAPL1 | CHAR/DATE | sim | Indicador/data de "aplicação" do rebate (1ª e 2ª aplicação) | grep bruto [INFERÊNCIA] |
| BDTAPL / BDTAPL1 | DATE | sim | Data de aplicação (vencimento) — 1ª e 2ª parcela | gan_23f.prg |
| BDTBAS / BDTBASE | DATE | sim | Data base de cálculo do rebate | grep bruto [INFERÊNCIA] |
| BDTEMIS | DATE | sim | Data de emissão da ficha de rebate | grep bruto [INFERÊNCIA] |
| BDTEST | DATE | sim | Data estimada | grep bruto [INFERÊNCIA] |
| BDTPOS | DATE | sim | Data de posicionamento | grep bruto [INFERÊNCIA] |
| BMOTIV1 / BMOTIV2 / BMOTIV3 | CHAR(30-40) | sim | Até 3 linhas de motivo/descrição do rebate (usadas na observação da nota de débito) | gan_23f.prg |
| BREPROV | LOGICAL/CHAR | sim | Indicador de reprovação do rebate | grep bruto [INFERÊNCIA] |
| BCFOR | NUMBER(13,2) | sim | Valor "custo fornecedor" (nome completo não confirmado; grep mostra `bcfor`) | grep bruto [INFERÊNCIA] |
| MPROD | CHAR(13) | sim | Código do produto (campo espelho, prefixo M) | grep bruto [INFERÊNCIA] |
| MDESC | CHAR(40) | sim | Descrição do produto | grep bruto [INFERÊNCIA] |
| MLINHA | CHAR | sim | Linha de produto | grep bruto [INFERÊNCIA] |
| MVPREP | NUMBER(13,2) | sim | Valor de reposição do produto (espelho de `ECADMAT.MVPREP`) | grep bruto [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto (padrão comum) [INFERÊNCIA] |

### Relacionamentos
- `BCOD`/`MPROD` → **ECADMAT** (`MCOD`) — produto do rebate.
- `BNFOR`/`BFOR` → **SCADGER** (`RCOD`) — fornecedor.
- `BSEQ` → **ECREBPOS** (`EFICHAREB`) — 1:N, posições/aplicações do rebate ao longo do tempo.
- `BSEQ` → **ECREBTAB** (fora do escopo — tabela de regras de rebate, `dbSeek(str(bseq,6)+"##")`).
- Gera lançamento em `TCPG`/`FCPBLOQ` (contas a pagar bloqueadas, fora do escopo) com
  `TPDOCBC = "BB:"+STR(BSEQ,6)` quando forma = depósito bancário.

### Rotinas .prg relevantes
- `gan_23f.prg` — motor de geração/aplicação de rebate (maior concentração de lógica, ~linhas 15280-16100+).
- `cpmail.prg` — processamento/atualização em lote de rebates via e-mail/relatório (contas a pagar).
- `pr_ped.prg` — consulta de rebate durante processo de pedido/compra.

### Observações / Inferências assumidas
- Comentário no código (`cpmail.prg:326`) afirma *"essa tabela já é temporária"* mesmo sendo uma
  tabela Oracle real — no contexto, refere-se ao fato de que o conteúdo de `ECREBATE` é tratado
  como uma fila de processamento (lida, processada e removida/atualizada), não a uma tabela
  `DbCreate` de sessão. **Não está marcada como [TABELA TEMPORÁRIA]** porque é persistida em Oracle
  entre execuções (confirmado por `SELECT`/`UPDATE ecrebate` via `Query()`).
- Muitos nomes de campo (ex.: `BCFOR`) foram vistos apenas uma vez no grep e podem ser abreviações
  ambíguas — confiança baixa nesses casos específicos.

---

## ECREBPOS

**Propósito de negócio:** Detalhe/posicionamento do rebate — cada linha representa uma "posição"
(aplicação) do rebate de uma ficha (`ECREBATE.BSEQ`) a um documento de compra específico
(pedido/nota), controlando período de vigência (`EDTINI`/`EDTFIM`), quantidade já utilizada
(`EQUANT_US`) versus quantidade limite (`EQUANT`), e cancelamento.

**Prefixo de campos:** `E`

**Chave de consulta / índice principal:**
- Ordem 1 (implícita via `DbSeek(wfab+wcod)`): fabricante+código de produto.
- Ordem 3: usada em `pr_ped.prg`/`ganlib1.prg` para consulta por produto.
- Ordem 5, 6: `ganlib2.prg` usa ordem 6 para `DbSeek(str(jndeb->jnumero,6))` — busca por número da nota de débito (`ENOTADEB`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ECODPRO | CHAR(13) | não | Código do produto (fabricante+código, chave de busca) | pr_ped.prg [INFERÊNCIA] |
| ECODPROPRI | CHAR(13) | sim | Código de produto próprio (SKU interno alternativo) | grep bruto [INFERÊNCIA] |
| ECODRETR | CHAR(13) | sim | Código de produto "retroativo"/retorno | grep bruto [INFERÊNCIA] |
| EFICHAREB | NUMBER(6) | não | Número da ficha de rebate (= `ECREBATE.BSEQ`) | gan_23f.prg |
| ECOMTRADE | CHAR/LOGICAL | sim | Indicador de comércio/trade marketing | grep bruto [INFERÊNCIA] |
| EDTINI / EDTFIM | DATE | sim | Data inicial e final de vigência da posição de rebate | gan_23f.prg |
| EDT_INCL / EDT_CANC | DATE | sim | Data de inclusão / data de cancelamento | gan_23f.prg |
| EHORA_INCL / EHORA_CANC | CHAR(8) | sim | Hora de inclusão / cancelamento | grep bruto [INFERÊNCIA] |
| EUSR_INCL / EUSR_CANC / EUSR_INT | CHAR(10) | sim | Usuário de inclusão / cancelamento / interno | grep bruto [INFERÊNCIA] |
| EMOT_CANC | CHAR(40) | sim | Motivo do cancelamento | grep bruto [INFERÊNCIA] |
| EFLAGLIM | LOGICAL/CHAR | sim | Indicador de limite atingido | grep bruto [INFERÊNCIA] |
| EFORNEC | CHAR(6-7) | sim | Fornecedor associado à posição | grep bruto [INFERÊNCIA] |
| ENOTADEB | NUMBER(6) | sim | Número da nota de débito gerada para o fornecedor (`jndeb->jnumero`) | ganlib2.prg |
| EPISCOF | NUMBER(5,2) | sim | Alíquota combinada de PIS/COFINS | gan_23f.prg |
| EPRECO_DE / EPRECO_POR | NUMBER(13,2) | sim | Preço "de" (referência) / preço "por" (com rebate aplicado) | grep bruto [INFERÊNCIA] |
| EQUANT | NUMBER(9,2) | sim | Quantidade limite da posição de rebate (0 = sem limite) | gan_23f.prg |
| EQUANT_US | NUMBER(9,2) | sim | Quantidade já utilizada/consumida | gan_23f.prg |
| EVBUNRE | NUMBER(13,2) | sim | Valor unitário bruto de rebate aplicado (`ROUND(EVRUNIT/(1-EPISCOF/100),2)`) | gan_23f.prg |
| EVRUNIT | NUMBER(13,2) | sim | Valor unitário do rebate (`Round(TMP_REBATE->VL_REB,2)`) | gan_23f.prg |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto (padrão comum) [INFERÊNCIA] |

### Relacionamentos
- `EFICHAREB` → **ECREBATE** (`BSEQ`) — posição pertence à ficha de rebate.
- `ECODPRO`/`ECODPROPRI` → **ECADMAT** — produto.
- `ENOTADEB` → **TLOJMOV** (fora do escopo, `jndeb->jnumero`/`jnumero`) — nota de débito lançada contra o fornecedor.
- Consumida durante conferência de pedido de compra em `fcarped` (fora do escopo) comparando
  `fcarped->cpdt` com `EDTINI`/`EDTFIM` para validar vigência.

### Rotinas .prg relevantes
- `gan_23f.prg` — geração de posições de rebate (2ª etapa do fluxo, grava `ECREBPOS` a partir de `TMP_REBATE`).
- `pr_ped.prg` — consulta de rebate aplicável durante o processo de pedido de compra.
- `ganlib1.prg` / `ganlib2.prg` — bibliotecas com consulta/baixa de posições por nota de débito.

### Observações / Inferências assumidas
- Nenhuma menção no consolidado; estrutura toda `[INFERÊNCIA]` a partir do grep e do contexto de
  negócio em `gan_23f.prg`.
- A relação `EQUANT == 0` significando "sem limite de quantidade" é uma inferência lógica a partir
  da condição `If ecrebpos->equant = 0 .or. ecrebpos->equant_us < ecrebpos->equant` (linha 2297 de
  `pr_ped.prg`) — deve ser validada com o time de negócio antes de reescrever a regra.

---

## ECREPOS

**Propósito de negócio:** Tabela de **custo de reposição consolidado por produto** (nível Brasil/
empresa, sem quebra por filial/UF — ver `ECREPOSUF` para a versão detalhada por UF). Alimenta o
módulo de precificação (`RPRECO`) e o cadastro de material (`ECADMAT`) com o custo de reposição
mais recente calculado a partir das entradas (`REQTE`→`RQTEF`/`RQTET`: quantidade fiscal/quantidade
em trânsito, referencial para o cálculo de custo médio ponderado).

**Prefixo de campos:** `R`

**Chave de consulta / índice principal:** `RCOD` (código do produto) — chave única por produto (não
há quebra por filial nesta tabela).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RCOD | CHAR(13) | não | Código do produto | rcusto.prg [INFERÊNCIA] |
| RTIP | CHAR | sim | Tipo do produto (espelho de `ECADMAT.MPROD`) | rcusto_prepara.prg |
| RLIN | CHAR | sim | Linha do produto (espelho de `ECADMAT.MLINHA`) | rcusto_prepara.prg |
| RDISP | NUMBER(5) | sim | Quantidade disponível/em disponibilidade | gan_23f.prg |
| RIPI | NUMBER(5,2) | sim | Alíquota de IPI (espelho de `ECADMAT.MIPI`) | rcusto_prepara.prg |
| RICM | NUMBER(5,2) | sim | Alíquota de ICMS (espelho de `ECADMAT.MICM`) | rcusto_prepara.prg |
| RPIS | NUMBER(5,2) | sim | Alíquota de PIS | rcusto.prg |
| RCONFINS | NUMBER(5,2) | sim | Alíquota de COFINS | rcusto.prg |
| RQTEF | NUMBER(9,2) | sim | Quantidade fiscal (base para cálculo de custo) | rcusto_prepara.prg |
| RQTET | NUMBER(9,2) | sim | Quantidade em trânsito | rcusto_prepara.prg |
| RCTMAT | NUMBER(13,2) | sim | Custo de material calculado (espelha para `ECADMAT.MVPREP`) | rcusto.prg |
| RCTMAT_AVP | NUMBER(13,2) | sim | Custo de material "AVP" (avaliação de preço/custo alternativo) | rcusto.prg |
| RCR_BNF | NUMBER(13,2) | sim | Crédito/custo "BNF" (Benefício fiscal?) — fórmula: `(custo c/ICMS + IPI − ICMS_BNF − COFINS − PIS + juros + benefício)/qtd` | rcusto.prg |
| RCRAVP_BNF | NUMBER(13,2) | sim | Variante AVP de `RCR_BNF` | rcusto.prg |

### Relacionamentos
- `RCOD` → **ECADMAT** (`MCOD`, especificamente `MFAB+MCOD` construído como `Substr(RCOD,1,2)+Substr(RCOD,3)`) — atualiza `MVPREP`, `MREPS`, `MVPREP_AVP`, `MCR_BNF`, `MCRAVP_BNF`, `MCRJUR_BNF` no cadastro de material.
- `RCOD` → **ECREPOSUF** (`RUCOD`) — versão detalhada por UF do mesmo produto.
- `RCOD` → **EC_ERE** (`RECOD`) — fonte de dados de entrada para o cálculo.

### Rotinas .prg relevantes
- `rcusto.prg` — motor principal de cálculo de custo, lê e atualiza `ECREPOS` e propaga para `ECADMAT`.
- `rcusto_prepara.prg` — preparação/apuração inicial dos valores de `ECREPOS` a partir das entradas.
- `gan_23f.prg` — consulta de disponibilidade (`RDISP`) em telas de rebate/estoque.
- `ganlib5.prg` — abertura da tabela (`USE ... ALIAS ecrepos`) em rotinas de processamento em lote.

### Observações / Inferências assumidas
- Sem menção no consolidado; toda a estrutura é `[INFERÊNCIA]`.
- `ECREPOS` parece ser a agregação nacional/empresa da mesma informação que `ECREPOSUF` guarda por
  UF — nomes de campo quase idênticos, exceto pelo prefixo `RU` vs `R` e pela ausência de `UF`/`FIL`
  na chave.

---

## ECREPOSUF

**Propósito de negócio:** Mesma finalidade de `ECREPOS` (custo de reposição), mas com granularidade
adicional por **UF** (e, quando "Custo por Filial" está ativo — RFS37004 — também por filial),
permitindo custo de reposição diferenciado por estado devido a diferenças de alíquota
interestadual/ICMS-ST.

**Prefixo de campos:** `RU`

**Chave de consulta / índice principal:** `RUCOD + RUF (+ RUFIL quando "Custo por Filial" ativo)` —
`DBSEEK(cCodigo + cUF)` ou `DBSEEK(aLinProd[_SKU] + Ret_ChUF(aLinProd[_FIL]) + IIF(lCusto_por_Filial, aLinProd[_FIL], ""))`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RUCOD | CHAR(13) | não | Código do produto | ganlib4.prg [INFERÊNCIA] |
| RUF | CHAR(2) | não | UF de referência do custo | ganlib5.prg [INFERÊNCIA] |
| RUFIL | CHAR(2) | sim | Filial (usado apenas quando regra "Custo por Filial" está ativa) | ganlib5.prg |
| RFIL | CHAR(2) | sim | Filial (variante de nome vista no grep, possivelmente sinônimo de `RUFIL`) | grep bruto [INFERÊNCIA] |
| RUDISP | NUMBER(5) | sim | Quantidade disponível por UF | gan_23f.prg |
| RUICM / RUIPI / RUPIS / RUCOFINS | NUMBER(5,2) | sim | Alíquotas de ICMS/IPI/PIS/COFINS específicas da UF | rcusto_prepara.prg [INFERÊNCIA] |
| RUQTEF / RUQTET | NUMBER(9,2) | sim | Quantidade fiscal / em trânsito, por UF | rcusto_prepara.prg [INFERÊNCIA] |
| RUCTMAT / RUCTMAT_AV | NUMBER(13,2) | sim | Custo de material / variante AVP, por UF | grep bruto [INFERÊNCIA] |
| RUCRBNF / RUCRAVPBNF | NUMBER(13,2) | sim | Crédito/custo BNF e variante AVP, por UF | grep bruto [INFERÊNCIA] |
| RUDISP | — | — | ver acima | — |

### Relacionamentos
- `RUCOD` → **ECADMAT** (`MCOD`) — produto.
- `RUCOD` → **ECREPOS** (`RCOD`) — consolidação nacional do mesmo produto.
- `RUCOD+RUF(+RUFIL)` → **EC_ERE** (`RECOD+REFIL`) — fonte dos dados de entrada por filial/UF.
- `RUCOD+RUF+RUFIL` → **FRSCOMP** (`RSCOD+RSFIL`, fora do escopo — itens de venda) — cruzamento em `rcusto_prepara.prg` para apurar disponibilidade/custo no momento da venda.

### Rotinas .prg relevantes
- `rcusto.prg` / `rcusto_simpl.prg` / `rcusto_prepara.prg` — cálculo de custo por UF/filial (projeto RFS37004 "Custo por Filial").
- `rpreco.prg` / `rpreco_simpl.prg` — precificação regionalizada.
- `ganlib4.prg` / `ganlib5.prg` — bibliotecas centrais, abertura de tabela e consultas em lote.

### Observações / Inferências assumidas
- O projeto RFS37004 ("Custo por Filial", comentários de Herman, fev/2020) introduziu a distinção
  entre custo por UF simples e custo por filial dentro da mesma tabela — o campo `RUFIL` só é
  preenchido quando o parâmetro `lCusto_por_Filial` está ativo; caso contrário, é usado vazio
  (`""`). Isso significa que a granularidade efetiva da chave pode variar conforme configuração do
  sistema, algo a considerar ao redesenhar a chave primária em uma reescrita.

---

## EDIEST

**Propósito de negócio:** Snapshot diário de **posição de estoque por produto** usado pelo motor de
geração de arquivos EDI (reposição automática/replenishment) para fornecedores/fabricantes — inclui
quantidade disponível, em rua (A/interna), pendente de recebimento, mostruário, física e pendências
de expedição. É consumida por `edi.prg` junto com `EDIVEN` (vendas) e `EDIGER`/`EDICPG`
(parametrização) para montar os arquivos texto enviados aos parceiros EDI.

**Prefixo de campos:** `S`

**Chave de consulta / índice principal:** Ordem 1: `SDT` (data) — usada em `DbGoTop()`/varredura
por período (`ediest->sdt < dDtIniRepos`, `ediest->sdt == dDtFim`) para expurgo e reprocessamento.
Não foi observada chave composta explícita por produto no grep disponível — provavelmente
`SDT + SCOD (+ SFIL/SEAN)` `[INFERÊNCIA]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| SDT | DATE | não | Data de referência do snapshot de estoque | edi.prg |
| SCOD | CHAR(13) | sim | Código do produto | edi.prg [INFERÊNCIA] |
| SFIL | CHAR(2) | sim | Filial | grep bruto [INFERÊNCIA] |
| SEAN | CHAR(13-14) | sim | Código de barras EAN do produto | grep bruto [INFERÊNCIA] |
| SQTE | NUMBER(9,2) | sim | Quantidade disponível em estoque | edi.prg |
| SQTE_MOST | NUMBER(9,2) | sim | Quantidade em mostruário | edi.prg |
| SQTE_TOT | NUMBER(9,2) | sim | Quantidade total (disponível + mostruário + outras) | edi.prg |
| SQTDERUAA | NUMBER(9,2) | sim | Quantidade na "Rua A" (área de armazenagem específica) | edi.prg |
| SQTDERUAI | NUMBER(9,2) | sim | Quantidade na "Rua I" | edi.prg |
| SQTDETERC | NUMBER(9,2) | sim | Quantidade em poder de terceiros | grep bruto [INFERÊNCIA] |
| SQTFISICO | NUMBER(9,2) | sim | Quantidade física contada | grep bruto [INFERÊNCIA] |
| SQTPENDREC | NUMBER(9,2) | sim | Quantidade pendente de recebimento | edi.prg |
| SPNDEXPCMP | NUMBER(9,2) | sim | Pendência de expedição de compra | grep bruto [INFERÊNCIA] |
| SPNDEXPVAR | NUMBER(9,2) | sim | Pendência de expedição de venda/variação | grep bruto [INFERÊNCIA] |
| SMIN / SMAX | NUMBER(9,2) | sim | Estoque mínimo / máximo parametrizado | grep bruto [INFERÊNCIA] |
| SQTEV | NUMBER(9,2) | sim | Quantidade vendida (referência para o dia) | grep bruto [INFERÊNCIA] |

### Relacionamentos
- `SCOD` → **ECADMAT** — produto.
- `SFIL` → filial (`GANEMP`, fora do escopo).
- Consumida junto com `EDIVEN` para compor o arquivo EDI enviado ao fornecedor (não há FK, é
  correlação por produto+data dentro da rotina `edi.prg`).

### Rotinas .prg relevantes
- `edi.prg` — única rotina fonte com lógica sobre `EDIEST` (expurgo de histórico antigo e geração/atualização do snapshot do dia).

### Observações / Inferências assumidas
- Uso extremamente concentrado (apenas 2 arquivos referenciam o alias) — toda a lógica de negócio
  está em `edi.prg`. Estrutura de campo `[INFERÊNCIA]` quase total, com baixa confiança nos nomes de
  campo além dos confirmados por atribuição direta (`SQTE*`, `SDT`, `SQTPENDREC`).
- Existe uma tabela irmã `EDITOT` (totais) citada em `edi.prg` mas fora do escopo desta análise —
  mencionada aqui apenas para contexto de relacionamento funcional.

---

## EDIDISP

**Propósito de negócio:** Cadastro de **disponibilidade/parametrização de produtos participantes do
EDI de reposição**, associando o produto (`DCOD`) a uma configuração de fornecedor/layout
(`DCODCONF`), controle de boletos/negociação e status de uso no processo de EDI.

**Prefixo de campos:** `D`

**Chave de consulta / índice principal:** Ordem 3: `DCODCONF` (código de configuração, usada em
`ediimp.prg` — `DbSeek(Str(EDIIMP->codconf,3))`); Ordem 1: provavelmente `DCOD` (produto) — usada
como ordem padrão em `ediimp.prg` após reindexação (`DbCreate` de `EDIDISP->(dbStruct())` para
arquivo temporário de importação).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DCOD | CHAR(13) | não | Código do produto (GAN) | cm_most_estoq.prg / gan_467.prg |
| DEAN | CHAR(13-14) | sim | Código de barras EAN do produto | gan_467.prg |
| DCODCONF | NUMBER(3) | sim | Código da configuração/fornecedor EDI associado | ediimp.prg |
| DEMP? / DQTE | NUMBER(9,2) | sim | Quantidade parametrizada/disponível | grep bruto [INFERÊNCIA] |
| DBOLETOS | NUMBER/LOGICAL | sim | Indicador ou quantidade de boletos vinculados | grep bruto [INFERÊNCIA] |
| DDTARQ | DATE | sim | Data do arquivo (importação/geração) | grep bruto [INFERÊNCIA] |
| DDTNEG | DATE | sim | Data de negociação | grep bruto [INFERÊNCIA] |
| DDTVAL | DATE | sim | Data de validade | grep bruto [INFERÊNCIA] |
| DHORAIMP | CHAR(8) | sim | Hora da importação | grep bruto [INFERÊNCIA] |
| DLIMITAVDF / DLIMITAVF | NUMBER(9,2) | sim | Limites de disponibilidade (variantes, possivelmente "limite a vender diário/final") | grep bruto [INFERÊNCIA] |
| DORIGEM | CHAR | sim | Origem do registro (import/manual) | grep bruto [INFERÊNCIA] |
| DSTATUS | CHAR(1) | sim | Status do registro no processo EDI | grep bruto [INFERÊNCIA] |
| DUSADO | LOGICAL | sim | Indicador de já utilizado/processado | grep bruto [INFERÊNCIA] |
| DUSR | CHAR(10) | sim | Usuário responsável pelo registro | grep bruto [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto (padrão comum) [INFERÊNCIA] |

### Relacionamentos
- `DCOD`/`DEAN` → **ECADBAR** (`CODGAN`) — cruzamento de código de barras (`edidisp->dcod==ecadbar->codgan` em `cm_most_estoq.prg`).
- `DCODCONF` → **EDIIMP** (fora do escopo — tabela/arquivo de importação de configuração EDI, `codconf`).
- `DCOD` → **EDICPG** (`GCOD`, mesmo produto em contexto de reposição — `PegaDiasPack(nfir, edicpg->gcd, edidisp->dcod)`).

### Rotinas .prg relevantes
- `ediimp.prg` — importação/geração de arquivo temporário a partir da estrutura de `EDIDISP`.
- `cm_most_estoq.prg` — consulta de disponibilidade de mostruário/estoque, cruza `EDIDISP` com `ECADBAR`/`EDICPG`.
- `gan_467.prg` (e variante `gan_467_old.prg`) — tela/relatório de manutenção de produtos EDI, lista `DCOD`/`DEAN`/`DCODCONF`.

### Observações / Inferências assumidas
- `EDIDISP` é a única tabela do domínio cujo `DbCreate` explícito foi encontrado no código —
  porém trata-se de criação de um **arquivo temporário local** (`cArqTMP`) copiando a estrutura de
  `EDIDISP` para uso transitório em `ediimp.prg` (linhas 554/659), **não** a criação da própria
  tabela `EDIDISP`, que é aberta normalmente como tabela persistente em outras rotinas. Portanto
  `EDIDISP` em si **não** é `[TABELA TEMPORÁRIA]`.
- Muitos nomes de campo (`DLIMITAVDF`, `DLIMITAVF`) têm baixa confiança de interpretação — vistos
  apenas no grep bruto, sem atribuição de valor com contexto de negócio explícito.

---

## EDIVEN

**Propósito de negócio:** Histórico diário de **vendas por produto/filial** usado como insumo de
demanda para o cálculo de reposição EDI (quanto foi vendido, para dimensionar quanto pedir ao
fornecedor). Compõe, junto com `EDIEST` (estoque) e `EDIGER`/`EDICPG` (parametrização), o núcleo de
dados do motor de reposição automática (`edi.prg`).

**Prefixo de campos:** `E`

**Chave de consulta / índice principal:** Ordem 1: `EDT` (data) — `DbGoTop()`/`DbSeek(DtoS(dDtFim))`
para expurgo e busca por data de fechamento. Gravação usa `EFIL + EFIL_VDA + ECOD` como filtro de
atualização (`UPDATE ... WHERE EFIL=? AND EFIL_VDA=? AND ECOD=?`), sugerindo chave composta
`EDT + EFIL + EFIL_VDA + ECOD` `[INFERÊNCIA]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EDT | DATE | não | Data de referência da venda | edi.prg |
| EFIL | CHAR(2) | sim | Filial de estoque/pedido | edi.prg |
| EFIL_VDA | CHAR(2) | sim | Filial onde a venda ocorreu (pode diferir de `EFIL` em vendas cross-filial) | edi.prg |
| ECOD | CHAR(13) | sim | Código do produto | edi.prg |
| EAN | CHAR(13-14) | sim | Código de barras EAN | grep bruto [INFERÊNCIA] |
| ECEP | CHAR(8) | sim | CEP (possível uso em EDI de e-commerce/entrega) | grep bruto [INFERÊNCIA] |
| ECGC | CHAR(14-18) | sim | CNPJ associado | grep bruto [INFERÊNCIA] |
| ECID | NUMBER(6) | sim | Código da cidade | grep bruto [INFERÊNCIA] |
| EENDER | CHAR | sim | Endereço | grep bruto [INFERÊNCIA] |
| ENOM | CHAR(40) | sim | Nome (cliente ou razão social) | grep bruto [INFERÊNCIA] |
| EPESSOA | CHAR(1) | sim | Tipo de pessoa (F/J) | grep bruto [INFERÊNCIA] |
| ETAB | CHAR | sim | Tabela de preço/referência | grep bruto [INFERÊNCIA] |
| EUF | CHAR(2) | sim | UF | grep bruto [INFERÊNCIA] |
| EQTE | NUMBER(9,2) | sim | Quantidade vendida (movimento considerado conforme `_TipoMvto`) | edi.prg |
| EQTEVF | NUMBER(9,2) | sim | Quantidade vendida "VF" (Venda Fora/Variação — conforme `_TipoMvtoVF`) | edi.prg |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto (padrão comum) [INFERÊNCIA] |

### Relacionamentos
- `ECOD` → **ECADMAT** — produto.
- `EFIL`/`EFIL_VDA` → filiais (`GANEMP`, fora do escopo).
- Consumida com `EDIEST` (mesma data/produto) dentro de `edi.prg` para dimensionar quantidade a
  repor (`nQtdeDisp`, `nQtdeTotal` etc.), sem FK declarada — correlação lógica no processamento.

### Rotinas .prg relevantes
- `edi.prg` — única rotina fonte com lógica sobre `EDIVEN` (expurgo, gravação diária de vendas, leitura para geração de arquivo EDI).

### Observações / Inferências assumidas
- Uso extremamente concentrado (2 arquivos apenas) — mesma observação de `EDIEST`.
- Campos como `ECEP`, `ECGC`, `ECID`, `EENDER`, `ENOM`, `EPESSOA`, `ETAB`, `EUF` foram capturados no
  grep bruto de `ediven->` mas **não têm nenhum contexto de atribuição visível** nos trechos
  analisados — é possível que pertençam a um uso genérico/dinâmico do alias (`FieldGet` por nome
  variável) em vez de referência direta `EDIVEN->CAMPO`; marcados com confiança baixa.

---

## EDIGER

**Propósito de negócio:** Tabela de **parametrização geral do processo EDI por executor/fornecedor**
— define, por "executor" (processo/fornecedor executor do EDI) e código de configuração
(`CODCONF`), o layout do arquivo a gerar, dias da semana em que deve rodar (`DAY2RUN`), se é
modelo P2P, e-mails de notificação e nome do arquivo de saída. É o ponto de entrada de `edi.prg`
para decidir quais arquivos gerar.

**Prefixo de campos:** nenhum prefixo fixo (campos com nomes descritivos diretos: `executor`,
`codconf`, `layout`, `arqsai`, etc.) — convenção distinta das demais tabelas do domínio, sugerindo
criação/uso mais recente ou por equipe diferente.

**Chave de consulta / índice principal:** `EXECUTOR` (ordem padrão, `DbSeek(cExecutor)`); Ordem 4
observada em `edifat.prg` para outro critério de busca `[INFERÊNCIA — provável CODFOR]`.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EXECUTOR | CHAR(8-10) | não | Identificador do processo/fornecedor executor do EDI | edi.prg |
| CODCONF | NUMBER(10) | sim | Código de configuração associado (vínculo com `EDIGERCP`) | edi.prg |
| CODFOR | CHAR(6-7) | sim | Código do fornecedor | gan_supply.prg |
| ARQSAI | CHAR(40-60) | sim | Nome/máscara do arquivo de saída a ser gerado | edi.prg |
| LAYOUT | NUMBER(1) | sim | Código do layout do arquivo (valores observados incluem "6" e "7") | edi.prg |
| P2P | LOGICAL | sim | Indicador de processo modelo P2P (Point-to-Point / Procure-to-Pay) | edi.prg |
| DAY2RUN | CHAR(7) | sim | Dias da semana em que o processo deve rodar (string tipo bitmask/dígitos, ex. `"1234567"`) | edi.prg |
| ALLFILS | LOGICAL | sim | Indicador de processar todas as filiais | grep bruto [INFERÊNCIA] |
| EMAIL1 / EMAIL2 | CHAR(60) | sim | E-mails de notificação (até 2) | grep bruto [INFERÊNCIA] |
| CD | CHAR/NUMBER | sim | Código do CD (Centro de Distribuição) associado | grep bruto [INFERÊNCIA] |
| LINHA | CHAR | sim | Linha de produto filtrada | grep bruto [INFERÊNCIA] |
| MARCA | CHAR | sim | Marca/fabricante filtrado | grep bruto [INFERÊNCIA] |
| SUMFRET | NUMBER(13,2)/LOGICAL | sim | Indicador ou valor de soma de frete | grep bruto [INFERÊNCIA] |
| TIPO | CHAR(1-2) | sim | Tipo de processo EDI | grep bruto [INFERÊNCIA] |
| TIPOEXC | CHAR | sim | Tipo de exceção | grep bruto [INFERÊNCIA] |
| TIPPED | CHAR | sim | Tipo de pedido associado | grep bruto [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto (padrão comum) [INFERÊNCIA] |

### Relacionamentos
- `EXECUTOR + CODCONF` → **EDIGERCP** (fora do escopo — tabela de detalhe por configuração, citada
  extensivamente junto de `EDIGER` mas fora da lista solicitada).
- `CODFOR` → **SCADGER** (`RCOD`) — fornecedor.
- `EXECUTOR` correlaciona-se com **EDICPG** (`GFORN`) e **EDIDISP** (`DCODCONF`) durante a geração
  do arquivo (sem FK declarada, apenas fluxo processual em `edi.prg`).

### Rotinas .prg relevantes
- `edi.prg` — motor de geração de arquivos EDI, lê `EDIGER` para decidir execução e layout.
- `edi_man.prg` — variante manual do processo EDI.
- `edifat.prg` — faturamento relacionado a EDI, usa ordem 4 de `EDIGER`.
- `gan_supply.prg` — consulta de fornecedor associado ao EDI (supply chain).
- `cpmail.prg` — notificação/processamento complementar via e-mail, referencia `EDIGERCP`.

### Observações / Inferências assumidas
- Esta é a tabela mais claramente "de parametrização/configuração" do domínio EDI — poucos campos
  monetários, predominância de flags e strings de controle de processo.
- `EDIGERCP` (citada dezenas de vezes junto a `EDIGER`) parece ser o detalhe 1:N de `EDIGER` por
  configuração — **fora do escopo solicitado**, mas relevante citar pois praticamente toda rotina
  que usa `EDIGER` também usa `EDIGERCP` em conjunto.

---

## EDICPG

**Propósito de negócio:** Parametrização de **reposição automática por produto/configuração** —
define, por produto (`GCOD`) e configuração de filial/CD (`GCD`), o fornecedor de reposição
(`GFORN`), condição de pagamento (`GCPGTO`), estoque mínimo/máximo, dias de cobertura de venda
(`GDIASVENDA`/`GDAY`) e parâmetros de embalagem múltipla — é a tabela consultada por `edi.prg` para
decidir a quantidade a pedir de cada produto ao fornecedor.

**Prefixo de campos:** `G`

**Chave de consulta / índice principal:** Ordem 1: `GCOD + _cdsp` (produto + código de dispersão/CD
— `DbSeek(cCodPro + _cdsp)`); também usado como `GCOD + GCD` (produto + filial) em `edi_svendas.prg`.
Consulta alternativa: `PRODUTO(14) + CD + FORNECEDOR` (`gan_supply.prg`:
`EDICPG->(DBSEEK((cproduto+SPACE(14-LEN(cproduto)))+ccd+cfornecedor))`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| GCOD | CHAR(14) | não | Código do produto (padded para 14 posições) | gan_supply.prg |
| GCD | CHAR(2) | sim | Código do CD/filial de reposição (ex.: "6V") | cm_most_estoq.prg |
| GFORN | CHAR(6-7) | sim | Fornecedor de reposição (referência a `SCADGER->RCOD`) | edi.prg |
| GCPGTO | CHAR(2) | sim | Condição de pagamento (referência a `TCPG_VEN->VCOD`) | grep bruto [INFERÊNCIA] |
| GEST_MIN / GEST_MAX | NUMBER(9) | sim | Estoque mínimo / máximo parametrizado | cm_most_estoq.prg |
| GDAY | NUMBER(3) | sim | Dias de cobertura de estoque alvo | cm_most_estoq.prg |
| GDIASVENDA | NUMBER(3) | sim | Janela (em dias) usada para calcular média de vendas | cm_most_estoq.prg |
| GOC | LOGICAL | sim | Indicador "usa código de barras/ocorrência" (`edicpg->goc .and. edidisp->(!eof())...`) | cm_most_estoq.prg |
| GQTDPEDEDI | NUMBER(9) | sim | Quantidade pedida via EDI (última/corrente) | grep bruto [INFERÊNCIA] |
| GEMB_M | NUMBER(9) | sim | Quantidade de embalagem múltipla (arredondamento de pedido) | grep bruto [INFERÊNCIA] |
| GFRET | NUMBER(13,2) | sim | Valor/indicador de frete | grep bruto [INFERÊNCIA] |
| GICM / GIPI | NUMBER(5,2) | sim | Alíquotas de ICMS/IPI de referência | grep bruto [INFERÊNCIA] |
| GMERC / GMERCLIQ | NUMBER(13,2) | sim | Valor de mercadoria / valor líquido de mercadoria | grep bruto [INFERÊNCIA] |
| GTX | NUMBER(5,2) | sim | Taxa aplicada (financeira ou de reposição) | grep bruto [INFERÊNCIA] |
| GUSER | CHAR(10) | sim | Usuário responsável pela parametrização | grep bruto [INFERÊNCIA] |
| GCD (dup.) | — | — | ver acima | — |
| TIPOMOV | CHAR(1-2) | sim | Tipo de movimento associado à reposição | grep bruto [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto (padrão comum) [INFERÊNCIA] |

### Relacionamentos
- `GCOD` → **ECADMAT** — produto.
- `GFORN` → **SCADGER** (`RCOD`) — fornecedor de reposição.
- `GCPGTO` → **TCPG_VEN** (`VCOD`) — condição de pagamento.
- `GCOD + _cdsp` → **EDIDISP** (`DCOD`) — disponibilidade/parametrização complementar do mesmo produto (`PegaDiasPack(nfir, edicpg->gcd, edidisp->dcod)`).
- `GCOD` → **EDITOT** (fora do escopo, `editot->ecod`) — totais de vendas/reposição do produto.
- `GFORN` == **EDIGER** (`CODFOR`) — validação cruzada de fornecedor no processo de geração (`edi.prg:1824`).

### Rotinas .prg relevantes
- `edi.prg` — consumo principal para cálculo de quantidade a repor.
- `cm_most_estoq.prg` — tela/relatório de "mostruário e estoque", exibe parâmetros de `EDICPG` ao operador.
- `edi_svendas.prg` — processamento de vendas para EDI, atualiza/consulta `EDICPG`.
- `gan_supply.prg` — consulta de fornecedor/CD associado ao produto (supply chain).

### Observações / Inferências assumidas
- O padding explícito de `GCOD` para 14 posições (`cproduto+SPACE(14-LEN(cproduto))`) em
  `gan_supply.prg` é uma evidência forte de que `GCOD CHAR(14)`, diferente do padrão `CHAR(13)`
  usado na maioria das outras tabelas do sistema para código de produto — vale conferir se há
  inconsistência de tamanho entre `EDICPG.GCOD` e `ECADMAT.MCOD` em uma eventual reescrita.

---

## ECADMOVSAPI

**Propósito de negócio:** Tabela de **regras de mapeamento contábil automatizado para o SAP** —
define, por evento/campo (`ICAMPO`), as contas de débito e crédito (`ICTADB`/`ICTACR`) e as chaves
de lançamento (`ICHVLANDB`/`ICHVLANCR`) usadas para gerar automaticamente os lançamentos contábeis
que alimentam `FSAPCTB`. É uma tabela de **parametrização de regras**, não de movimento
transacional — cada linha representa uma regra de como contabilizar um determinado tipo de evento
fiscal/financeiro.

**Prefixo de campos:** `I`

**Chave de consulta / índice principal:** Ordem 1: chave composta por evento (`cChave`, construída
a partir do tipo de documento/situação — ex. `frsaid->stipdoc+frsaid->ssubcod` ou
`ecadmovsapc->ccod+ecadmovsapc->csubcod`), usada em `DbSeek`/`OrdKeyVal()` para localizar todas as
regras aplicáveis a um evento e iterar (`DO WHILE ... OrdKeyVal() = cChave`).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ICOD | CHAR | não | Código da regra/tipo de evento (situação/documento) — base da chave composta | sap_cont_auto.prg [INFERÊNCIA] |
| ISUBCOD | CHAR(1) | sim | Subcódigo (situação — ex.: A/Z/Y/R, espelhando `ERENT.TSUBCOD`/`FRSAID.SSUBCOD`) | rel_sup_cutoff_receitas.prg [INFERÊNCIA] |
| INIVEL | NUMBER | sim | Nível de regra (permite múltiplas regras por evento, priorizadas) | grep bruto [INFERÊNCIA] |
| ICAMPO | CHAR(60) | sim | Fórmula/expressão do campo a ser calculado no lançamento (ex.: contém `"date()"`, substituído dinamicamente por `fnfserv->fnfdt`) | bi_carga_lancamentos.prg |
| ICTADB | CHAR(10) | sim | Conta contábil de débito | bi_carga_lancamentos.prg |
| ICTACR | CHAR(10) | sim | Conta contábil de crédito | bi_carga_lancamentos.prg |
| ICHVLANDB | CHAR | sim | Chave/complemento de lançamento a débito | bi_carga_lancamentos.prg |
| ICHVLANCR | CHAR | sim | Chave/complemento de lançamento a crédito | bi_carga_lancamentos.prg |
| IOBJRESDB | CHAR | sim | Objeto de resultado (centro de custo/lucro) a débito | grep bruto [INFERÊNCIA] |
| IOBJRESCR | CHAR | sim | Objeto de resultado (centro de custo/lucro) a crédito | grep bruto [INFERÊNCIA] |
| ITIPVALDB | CHAR(1) | sim | Tipo de valor a débito (ex.: fixo/calculado/percentual) | grep bruto [INFERÊNCIA] |
| ITIPVALCR | CHAR(1) | sim | Tipo de valor a crédito | grep bruto [INFERÊNCIA] |
| IRZEDB | CHAR | sim | Razão/rateio a débito | grep bruto [INFERÊNCIA] |
| IRZECR | CHAR | sim | Razão/rateio a crédito | grep bruto [INFERÊNCIA] |

### Relacionamentos
- `ICOD+ISUBCOD` correlaciona-se com `FRSAID.STIPDOC+FRSAID.SSUBCOD` e `ERENT.TTIPDOC+ERENT.TSUBCOD`
  (mesmo padrão de "tipo documento + subcódigo contábil" usado nas tabelas de nota fiscal) — é a
  regra que decide como lançar contabilmente cada tipo de documento de entrada/saída.
  `[INFERÊNCIA — correlação lógica, sem FK declarada]`
- `ICTADB`/`ICTACR` → plano de contas SAP (fora do escopo, tabela de contas contábeis).
- Gera, via `sap_cont_auto.prg`, registros em **ECADMOVSAP** (fora do escopo — movimento contábil
  efetivo, distinto de `ECADMOVSAPI` que é a tabela de *regras*) e, mais adiante, alimenta
  **FSAPCTB**.

### Rotinas .prg relevantes
- `sap_cont_auto.prg` — motor de contabilização automática, lê `ECADMOVSAPI` como fonte de regras.
- `bi_carga_lancamentos.prg` — carga de lançamentos analíticos para BI, itera as regras de `ECADMOVSAPI` aplicando-as a cada documento fiscal.
- `rel_sup_cutoff_receitas.prg` — relatório de corte de receitas, usa a chave `STIPDOC+SSUBCOD` para localizar a regra aplicável.

### Observações / Inferências assumidas
- Não confundir com `ECADMOVSAP`/`ECADMOVSAPC` (citadas no código mas fora do escopo solicitado) —
  `ECADMOVSAPI` é especificamente a tabela de **regras/parâmetros** (sufixo "I" = provavelmente
  "Instruções" ou "Índice de regras"), enquanto as demais são tabelas de movimento.
- O campo `ICAMPO` contendo literalmente a string `"date()"` (função xHarbour) embutida como texto,
  substituída em tempo de execução por outra expressão (`fnfserv->fnfdt`), é uma evidência de que a
  tabela armazena **fórmulas como texto livre interpretado em runtime** — um padrão de "regra como
  dado" que precisa ser cuidadosamente redesenhado em uma reescrita (motor de regras vs. SQL
  estático).

---

## FSAPCTB

**Propósito de negócio:** **Fila/staging de lançamentos contábeis destinados ao SAP** — cada
registro representa um documento (nota de entrada, nota de saída, nota de serviço) pendente ou já
processado de contabilização, identificado por uma `REFERENCIA` codificada por prefixo de tipo de
documento (`"NS"` = Nota de Saída, `"NE"` = Nota de Entrada, códigos de `_CodSrv` = Nota de
Serviços) seguida da chave do documento de origem. É a ponte entre os documentos fiscais (`ERENT`,
`FRSAID`, `FRSERV`) e a tabela de movimento contábil interno `FMOVCTB`.

**Prefixo de campos:** nenhum prefixo fixo (nomes descritivos diretos).

**Chave de consulta / índice principal:**
- Ordem 2: `CTARAZCONT` (provável — usada em `libcontabil.prg` via `DbSeek(cCodEst)`, contexto de
  razão contábil) `[INFERÊNCIA parcial]`.
- Ordem 3: `DTREGISTRO` (data de registro) — usada para expurgo de histórico
  (`DbSetOrder(3),DbSeek(Dtos(dDtRegistro),.t.)` / `DbGoTop()` + varredura `dtregistro<=cMenorDt`).
- Busca funcional mais comum: `DbSeek(jserie+str(jchaveserv,9))` ou `DbSeek("NE"+jfilnf+str(nRemito,9)+jserie)` — ou seja, a chave de negócio efetiva é `REFERENCIA` (que embute tipo+filial+documento+série), não necessariamente a ordem corrente.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DOCTO | CHAR(20) | sim | Número/identificador do documento contábil (chave, junto com `REFERENCIA`, para localizar em `FMOVCTB`: `docto+referencia`) | atualizabasectb.prg |
| DOCTOEST | CHAR(20) | sim | Documento estendido/relacionado (variante de `DOCTO`) | grep bruto [INFERÊNCIA] |
| REFERENCIA | CHAR(20) | sim | Chave codificada do documento de origem: prefixo de 2 caracteres (`NS`=Saída, `NE`=Entrada, ou código de serviço `_CodSrv`) + filial + número + série | atualizabasectb.prg |
| DTDOCTO | DATE | sim | Data do documento de origem | atualizabasectb.prg |
| DTREGISTRO | DATE (armazenado como string `DToS`) | sim | Data de registro do lançamento na fila SAP | libcontabil.prg |
| TIPO | CHAR(2) | sim | Tipo de lançamento SAP (valores observados: `DR`, `KR` — tipos de documento contábil SAP, ex. fatura/lançamento) | atualizabasectb.prg |
| MONTANTE | NUMBER(15,2) | sim | Valor monetário do lançamento | grep bruto [INFERÊNCIA] |
| CHVLANC | CHAR | sim | Chave do lançamento contábil (usada em `ecadmovsapi->ichvlandb`/`ichvlancr` para montar o lançamento) | grep bruto [INFERÊNCIA] |
| CTARAZCONT | CHAR | sim | Conta/razão contábil de destino | libcontabil.prg [INFERÊNCIA] |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo técnico da migração DBF→Oracle | grep bruto (padrão comum) [INFERÊNCIA] |

### Relacionamentos
- `REFERENCIA` (prefixo `"NE"` + `TFIL` + `TDOCINT` + `TSERIE`) → **ERENT** (`TFIL+TDOCINT+TSERIE`)
  — documento de entrada de origem do lançamento contábil.
- `REFERENCIA` (prefixo `"NS1"`/`"NS"` + filial + número + série) → **FRSAID** (fora do escopo direto,
  documento de saída) — documento de venda de origem.
- `REFERENCIA` (prefixo de serviço, `_CodSrv`) → **FRSERV_C** (fora do escopo — notas de serviço).
- `DOCTO + REFERENCIA` → **FMOVCTB** (fora do escopo — tabela de movimento contábil consolidado,
  destino final do processamento: `fmovctb->docctb := fsapctb->docto`, etc.).
- Regras de contabilização aplicadas via **ECADMOVSAPI** (mesmo domínio) para decidir contas de
  débito/crédito antes de gravar em `FSAPCTB`/`FMOVCTB`.

### Rotinas .prg relevantes
- `atualizabasectb.prg` — processa a fila `FSAPCTB`, decompõe `REFERENCIA` por prefixo de tipo
  (NS/NE/serviço) e grava o lançamento equivalente em `FMOVCTB`.
- `libcontabil.prg` — biblioteca de rotinas contábeis, expurgo de `FSAPCTB` por data.
- `lista_pend_tcrec.prg` — lista pendências de contas a receber/lançamentos cruzando `FSAPCTB` com `TLOJMOV`.
- `sap_cont_auto.prg` — geração automática de lançamentos que alimentam `FSAPCTB` a partir das regras de `ECADMOVSAPI`.

### Observações / Inferências assumidas
- O campo `REFERENCIA` é a peça central de integração de todo o domínio contábil — a decodificação
  observada em `atualizabasectb.prg` (posições fixas dentro da string, ex.
  `SubStr(fsapctb->referencia,3,1)`, `SubStr(...,4,2)`, `SubStr(...,6,6)`, `SubStr(...,12,2)`) indica
  um formato de posição fixa tipo `PP` (2) + `E`(1, empresa) + `FF`(2, filial) + `DDDDDD`(6,
  documento) + `SS`(2, série) — este layout preciso deve ser validado com o time de contabilidade
  antes de qualquer reescrita, pois é crítico para o cruzamento fiscal↔contábil.
- `TIPO` com valores `DR`/`KR` são nomenclaturas típicas de tipos de documento **SAP FI** (Debit
  memo / Invoice receipt), reforçando que esta tabela é a interface direta com o ERP SAP corporativo
  (não o GAN em si).

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    ERENT ||--o{ ERECOMP : "TEMP+TFIL+TDOCINT = REEMP+REFIL+REDOCINT"
    ERENT ||--o{ EREMAT_CP : "TEMP+TFIL+TDOCINT = EEMP+EFIL+EREMITO (itens so-livro-fiscal)"
    ERENT ||--o| FSAPCTB : "TFIL+TDOCINT+TSERIE = REFERENCIA (prefixo NE)"
    ERENT }o--|| SCADGER : "TFOR = RCOD (fornecedor)"
    ERENT }o--o| FRSAID : "TDOCFAT+TSERIE_FAT+TFIL = SNUMDOC+SSERIE+SFIL (nota original devolvida)"
    ERENT ||--o{ FNF_REF : "TEMP+TFIL+TDOCINT = KEYDOC_ORI"

    ERECOMP }o--|| ECADMAT : "RECOD = MCOD"
    ERECOMP }o--o| EC_ERE : "RECOD = RECOD"
    ERECOMP }o--o| ECREPOSUF : "RECOD+REUF = RUCOD+RUF"

    EC_ERE }o--|| ECADMAT : "RECOD = MCOD"
    EC_ERE }o--o| ECREPOSUF : "RECOD+REFIL = RUCOD+RUFIL"
    EC_ERE }o--|| ERENT : "REEMP+REFIL+REDOCINT = TEMP+TFIL+TDOCINT"

    ECREPOS ||--o{ ECREPOSUF : "RCOD = RUCOD (consolidado nacional -> por UF)"
    ECREPOS }o--|| ECADMAT : "RCOD = MCOD (atualiza MVPREP/MCR_BNF)"
    ECREPOSUF }o--o| EC_ERE : "RUCOD+RUF = RECOD+REUF"

    ECREBATE ||--o{ ECREBPOS : "BSEQ = EFICHAREB"
    ECREBATE }o--|| SCADGER : "BNFOR = RCOD (fornecedor)"
    ECREBATE }o--|| ECADMAT : "BCOD = MCOD (produto)"

    CARGAENTCP }o--|| SCADGER : "CODFOR = RCOD (fornecedor)"
    CARGAENTCP ..|> ERENT : "precede geracao do remito (sem FK direta)"

    EDIGER ||--o{ EDICPG : "correlacao processual (executor/fornecedor)"
    EDICPG }o--|| SCADGER : "GFORN = RCOD (fornecedor de reposicao)"
    EDICPG }o--o| EDIDISP : "GCOD+_cdsp = DCOD (mesmo produto)"
    EDIDISP }o--|| ECADMAT : "DCOD = MCOD"
    EDIEST }o--o| EDIVEN : "mesma data/produto (correlacao processual, sem FK)"
    EDIVEN }o--|| ECADMAT : "ECOD = MCOD"

    ECADMOVSAPI ..|> FSAPCTB : "regras de contabilizacao geram lancamentos"
    FSAPCTB }o--o| ERENT : "REFERENCIA (NE) = TFIL+TDOCINT+TSERIE"

    ERENT {
        number TEMP PK
        char TFIL PK
        number TDOCINT PK
        char TTIPDOC PK
        number TDOCFAT
        char TSERIE_FAT
        char TFOR
        number TMERC
        number TICM
        char TCHAVE_NFE
    }
    ERECOMP {
        number REEMP PK
        char REFIL PK
        number REDOCINT PK
        char RECOD PK
        number REQTE
        number REUNIT
        number REC_ICM
        number REC_ICMST
    }
    EC_ERE {
        number REEMP
        char REFIL
        char RECOD
        char REUF
        number REQTE
    }
    CARGAENTCP {
        number CARGA PK
        char FILIAL PK
        date DATA PK
        char CODFOR
        char CNPJ
        char NOTA
    }
    EREMAT_CP {
        number EEMP PK
        char EFIL PK
        number EREMITO PK
        char EID_MAT
        number EQTE
    }
    ECREBATE {
        number BSEQ PK
        char BNFOR
        char BCOD
        char BFORM
        number BVBUNRE
    }
    ECREBPOS {
        char ECODPRO
        number EFICHAREB FK
        date EDTINI
        date EDTFIM
        number EQUANT
        number EVRUNIT
    }
    ECREPOS {
        char RCOD PK
        number RCTMAT
        number RCR_BNF
        number RQTEF
    }
    ECREPOSUF {
        char RUCOD PK
        char RUF PK
        char RUFIL
        number RUDISP
    }
    EDIEST {
        date SDT PK
        char SCOD
        number SQTE
        number SQTPENDREC
    }
    EDIDISP {
        char DCOD PK
        char DEAN
        number DCODCONF
    }
    EDIVEN {
        date EDT PK
        char EFIL PK
        char EFIL_VDA PK
        char ECOD PK
        number EQTE
    }
    EDIGER {
        char EXECUTOR PK
        number CODCONF
        char CODFOR
        char ARQSAI
        number LAYOUT
    }
    EDICPG {
        char GCOD PK
        char GCD PK
        char GFORN
        number GEST_MIN
        number GDIASVENDA
    }
    ECADMOVSAPI {
        char ICOD PK
        char ISUBCOD PK
        char ICTADB
        char ICTACR
        char ICAMPO
    }
    FSAPCTB {
        char DOCTO
        char REFERENCIA
        date DTREGISTRO
        char TIPO
        number MONTANTE
    }
```
