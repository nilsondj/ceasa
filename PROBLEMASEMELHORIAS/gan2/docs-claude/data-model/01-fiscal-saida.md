# Modelo de Dados — Domínio: Tabelas Fiscais de Saída (Notas Fiscais de Venda / NFe)

> Sistema GAN (xHarbour/Harbour sobre AIX, banco Oracle). Documento reconstruído por engenharia reversa do código-fonte
> (`*.prg`, raiz `PROBLEMASEMELHORIAS/gan2`), sem acesso a DDL original.
>
> **Fontes usadas:**
> 1. `docs-claude/appendix/_consolidado_analises_legadas.md` — análises técnicas anteriores, **validadas em produção**
>    (AIX - FastPAF - Produção, Oracle 17.3.1.279). Tratada como fonte primária onde disponível.
> 2. Grep exaustivo de `ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, `DbCreate`, `IsTableOracle()` e SQL embutido (`TCQuery`/`Query`)
>    em todos os `.prg` da raiz do projeto (1436 arquivos). Tudo que não vem do item 1 está marcado **[INFERÊNCIA]**.
>
> Todas as tabelas abaixo foram confirmadas como migradas para Oracle via padrão `IsTableOracle("<tabela>")` no código
> (projeto interno "RFS36907 — Migração Oracle"), exceto onde explicitamente marcado como **[TABELA TEMPORÁRIA]**.

---

## FRSAID

**Propósito de negócio:** Cabeçalho das Notas Fiscais de Saída (vendas ao consumidor, NFe/NFCe modelo 55/65, simples remessa, trocas, etc.). É a tabela central de todo o domínio fiscal de saída — praticamente todas as demais tabelas do domínio se relacionam com ela pela chave composta SEMP+SFIL+STIPDOC+SNUMDOC+SSERIE.

**Prefixo de campos:** S (a maioria); alguns campos legados fogem do padrão (ver seção "Campos atípicos" abaixo).

**Chave de consulta / índice principal:** `STR(SEMP,1) + SFIL + STR(SNUMDOC,6) + SSERIE` (índice 1, confirmado por dezenas de `DbSetOrder(1), DbSeek(...)` em `ganlib1.prg`, `ganlib3.prg`, `gan_1.prg`, `ver_media.prg`). Em alguns pontos a busca é feita com `STIPDOC` incluído na composição lógica (`SEMP+SFIL+STIPDOC+SNUMDOC+SSERIE`), mas o índice físico 1 confirmado no código é o acima.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| SEMP | NUMBER(1) | provável NOT NULL (parte de chave) | Empresa | consolidado_analises_legadas.md |
| SFIL | CHAR(2) | provável NOT NULL (parte de chave) | Filial | consolidado_analises_legadas.md |
| STIPDOC | CHAR(2) | provável NOT NULL | Tipo de documento (ex.: NF, TP, RR, DV — ver ECADMOV) | consolidado_analises_legadas.md |
| SNUMDOC | NUMBER(6) | provável NOT NULL (parte de chave) | Número do documento | consolidado_analises_legadas.md |
| SDTDOC | DATE | | Data do documento | consolidado_analises_legadas.md |
| SSERIE | CHAR(2) | provável NOT NULL (parte de chave) | Série | consolidado_analises_legadas.md |
| SSERIE_NFE | CHAR(3) | | Série da NFe (formato SEFAZ, pode divergir de SSERIE) | consolidado_analises_legadas.md |
| SSERIE_DV | CHAR(2) [INFERÊNCIA] | | Série de devolução associada | ganlib1.prg / ganlib3.prg |
| STAB | CHAR(2) | | Tabela de venda/preço (referencia tabela de preços) | consolidado_analises_legadas.md |
| STABF | CHAR(2) [INFERÊNCIA] | | Tabela de preço (filial?) — variante de STAB | ganlib1.prg |
| STABORIG | CHAR(2) [INFERÊNCIA] | | Tabela de preço de origem (antes de troca/renegociação) | ganlib1.prg |
| SPED | NUMBER(7) | | Número do pedido de origem | consolidado_analises_legadas.md |
| SLOTE | CHAR/NUMBER [INFERÊNCIA] | | Lote de processamento/expedição | ganlib1.prg |
| SCLI | CHAR(7) | | Código do cliente (FK lógica p/ SCADGER) | consolidado_analises_legadas.md |
| VCLI | CHAR(7) [INFERÊNCIA] | | Cliente alternativo (variante de SCLI, uso pontual) | gan_467.prg |
| CLI_DEST | CHAR(7) [INFERÊNCIA] | | Cliente de destino (quando destinatário ≠ comprador) | ganlib3.prg |
| FILIAL_CLI | CHAR(2) [INFERÊNCIA] | | Filial do cliente | ganlib3.prg |
| SVEND | CHAR(7) [INFERÊNCIA] | | Vendedor | ganlib1.prg |
| SUSER | CHAR(10) [INFERÊNCIA] | | Usuário que emitiu/alterou o registro | ganlib1.prg |
| SCOMIS_C | NUMBER [INFERÊNCIA] | | Comissão do caixa/operador | ganlib1.prg |
| SCOMIS_V | NUMBER [INFERÊNCIA] | | Comissão do vendedor | ganlib1.prg |
| SPGCOMIS | CHAR(1)/L [INFERÊNCIA] | | Indicador de pagamento de comissão | ganlib1.prg |
| SMERC | NUMBER(16,2) | | Valor da mercadoria | consolidado_analises_legadas.md |
| SIPI | NUMBER(14,2) | | Valor do IPI | consolidado_analises_legadas.md |
| SICM | NUMBER(14,2) | | Valor do ICMS | consolidado_analises_legadas.md |
| SIPI_IMP | NUMBER [INFERÊNCIA] | | Valor de IPI de produto importado | ganlib3.prg |
| SPIS | NUMBER(10,2) [INFERÊNCIA por analogia a TPIS/ERENT] | | Valor do PIS | ganlib1.prg |
| SCONFINS | NUMBER(10,2) [INFERÊNCIA] | | Valor da COFINS | ganlib1.prg |
| SFRETE | NUMBER [INFERÊNCIA] | | Valor do frete | ganlib1.prg |
| SFRET | NUMBER [INFERÊNCIA] | | Valor de frete (campo alternativo/legado a SFRETE) | ganlib1.prg |
| CUSTOFRETE | NUMBER [INFERÊNCIA] | | Custo do frete | ganlib3.prg |
| SDESPSRV | NUMBER [INFERÊNCIA] | | Despesa de serviço agregada à nota | ganlib1.prg |
| SVRFRETCTB | NUMBER [INFERÊNCIA] | | Valor de frete para fins contábeis | ganlib1.prg |
| IPIDEVOL | NUMBER [INFERÊNCIA] | | Valor de IPI devolvido | ganlib3.prg |
| SCHAVE_NFE | VARCHAR2(44) | | Chave de acesso da NFe | consolidado_analises_legadas.md |
| CSTAT | VARCHAR2(4) | | Código de status de retorno da SEFAZ | consolidado_analises_legadas.md |
| DIGEST_V | VARCHAR2 [INFERÊNCIA] | | Digest value do XML assinado da NFe | ganlib3.prg |
| PROTOCOLO | VARCHAR2(20) [INFERÊNCIA, por analogia a FNFSERV->PROCOTOL] | | Número do protocolo de autorização SEFAZ | ganlib3.prg |
| SFINNFE | CHAR(2) [INFERÊNCIA] | | Finalidade da NFe (1=Normal, 2=Complementar, 3=Ajuste, 4=Devolução) | ganlib3.prg |
| SMOD_FISC | CHAR(2) [INFERÊNCIA] | | Modelo fiscal do documento (55=NFe, 65=NFCe) | ganlib3.prg |
| SNOP | CHAR(5) [INFERÊNCIA, por analogia a TNOP/ERENT] | | Natureza da operação (CFOP/descrição) | ganlib1.prg |
| SLST | CHAR [INFERÊNCIA] | | Situação tributária (lista de status) | ganlib1.prg |
| SCANC | NUMBER(38) (armazenado, mas tratado como lógico .T./.F. no código) | | Indicador de cancelamento da nota (0/.F.=ativa, 1/.T.=cancelada) | consolidado_analises_legadas.md |
| SNF | CHAR/NUMBER [INFERÊNCIA] | | Referência a outro número de NF (uso pontual) | ganlib3.prg |
| SNFENTR | NUMBER [INFERÊNCIA] | | Número da NF de entrada relacionada (troca/devolução) | ganlib3.prg |
| SNF_BONIF | NUMBER [INFERÊNCIA] | | NF de bonificação vinculada | ganlib3.prg |
| SBCICM | NUMBER [INFERÊNCIA] | | Base de cálculo do ICMS | ganlib1.prg |
| SICMSGLOSA | NUMBER [INFERÊNCIA] | | Valor de ICMS glosado | ganlib1.prg |
| SSTAB | CHAR [INFERÊNCIA] | | Tabela de ICMS-ST aplicada | ganlib1.prg |
| SSTBASE | NUMBER [INFERÊNCIA] | | Base de cálculo do ICMS-ST | ganlib1.prg |
| SSTBCICM | NUMBER [INFERÊNCIA] | | Base de cálculo ICMS-ST (variante) | ganlib1.prg |
| SSTICM | NUMBER [INFERÊNCIA] | | Valor do ICMS-ST | ganlib1.prg |
| SSUBICM | NUMBER [INFERÊNCIA] | | ICMS substituído | ganlib1.prg |
| BCFCP | NUMBER [INFERÊNCIA] | | Base de cálculo do FCP (Fundo de Combate à Pobreza) | ganlib3.prg |
| BCFCPST | NUMBER [INFERÊNCIA] | | Base de cálculo do FCP-ST | ganlib3.prg |
| BCFCPSTRET | NUMBER [INFERÊNCIA] | | Base de cálculo do FCP-ST retido | ganlib3.prg |
| FCP_DIFAL | NUMBER [INFERÊNCIA] | | Valor do FCP sobre DIFAL | ganlib3.prg |
| VFCP | NUMBER [INFERÊNCIA] | | Valor do FCP | ganlib3.prg |
| VFCPST | NUMBER [INFERÊNCIA] | | Valor do FCP-ST | ganlib3.prg |
| VFCPSTRET | NUMBER [INFERÊNCIA] | | Valor do FCP-ST retido | ganlib3.prg |
| VRDIFAL | NUMBER [INFERÊNCIA] | | Valor do DIFAL (diferencial de alíquota interestadual) | ganlib3.prg |
| VR_DIFAL | NUMBER [INFERÊNCIA] | | Valor do DIFAL (campo alternativo/duplicado) | ganlib3.prg |
| VRST_RV | NUMBER [INFERÊNCIA] | | Valor de ICMS-ST retido na venda | ganlib3.prg |
| P_VFCPUFDE | NUMBER(5,2) [INFERÊNCIA] | | % FCP UF destino | ganlib3.prg |
| P_VICMSUFD | NUMBER(5,2) [INFERÊNCIA] | | % ICMS UF destino | ganlib3.prg |
| P_VICMSUFR | NUMBER(5,2) [INFERÊNCIA] | | % ICMS UF remetente | ganlib3.prg |
| SFILCX | CHAR(2) [INFERÊNCIA] | | Filial do caixa que emitiu | ganlib1.prg |
| SNUMCX | NUMBER [INFERÊNCIA] | | Número do caixa | ganlib1.prg |
| SHORAINI | CHAR/DATETIME [INFERÊNCIA] | | Hora de início do atendimento | ganlib1.prg |
| SHORAFIM | CHAR/DATETIME [INFERÊNCIA] | | Hora de fim do atendimento | ganlib1.prg |
| SHRDOC | CHAR/DATETIME [INFERÊNCIA] | | Hora do documento | ganlib1.prg |
| SROMANEIO | NUMBER [INFERÊNCIA] | | Número do romaneio de expedição | ganlib1.prg |
| SROMSEQ | NUMBER [INFERÊNCIA] | | Sequência dentro do romaneio | ganlib1.prg |
| SQUANTVOL | NUMBER [INFERÊNCIA] | | Quantidade de volumes | ganlib1.prg |
| SPESOPROD | NUMBER [INFERÊNCIA] | | Peso do(s) produto(s) | ganlib1.prg |
| SPROFORMA | L/CHAR [INFERÊNCIA] | | Indicador de nota proforma | ganlib1.prg |
| SREMITO | NUMBER [INFERÊNCIA] | | Número de remito (documento interno associado) | ganlib1.prg |
| SREVENDA | L [INFERÊNCIA] | | Indicador de revenda | ganlib1.prg |
| SPONTE | CHAR [INFERÊNCIA] | | Ponte/integração associada | ganlib1.prg |
| SPRT | NUMBER [INFERÊNCIA, comparado com "<7" em gan_467.prg] | | Código de prioridade/status de impressão | gan_467.prg |
| STRANS | CHAR(7) [INFERÊNCIA] | | Transportadora | ganlib1.prg |
| STIPFRETE | CHAR(1) [INFERÊNCIA] | | Tipo de frete (CIF/FOB) | ganlib1.prg |
| SVF | CHAR [INFERÊNCIA] | | Venda futura / indicador de VF | ganlib1.prg |
| SFILVF | CHAR(2) [INFERÊNCIA] | | Filial de venda futura | ganlib1.prg |
| SFIL_DEST | CHAR(2) [INFERÊNCIA] | | Filial de destino (transferência/coleta) | ganlib1.prg |
| SFIL_EST | CHAR(2) [INFERÊNCIA] | | Filial de estoque | ganlib1.prg |
| SFIL_ORIG | CHAR(2) [INFERÊNCIA] | | Filial de origem | ganlib1.prg |
| FIL_OPLOG | CHAR(2) [INFERÊNCIA] | | Filial do operador logístico (DMND0001872 — Fast Shop) | gan_467.prg |
| SEXTRA | CHAR/L [INFERÊNCIA] | | Indicador de item extra | ganlib1.prg |
| S_EXPRS | CHAR/L [INFERÊNCIA] | | Indicador de entrega expressa | ganlib1.prg |
| S_EXPURA | CHAR/L [INFERÊNCIA] | | Indicador de expurgo (exclusão lógica) | ganlib1.prg |
| PFILIAL | CHAR(2) [INFERÊNCIA] | | Filial (campo alternativo, sem prefixo S) | ganlib1.prg |
| PRODUCAO | CHAR/L [INFERÊNCIA] | | Indicador de nota gerada em ambiente de produção | ganlib1.prg |
| SFLAGCTB | CHAR(1) [INFERÊNCIA] | | Flag de contabilização | ganlib1.prg |
| SFLAGCTBLQ | CHAR(1) [INFERÊNCIA] | | Flag de contabilização líquida | ganlib1.prg |
| SENC_CP | NUMBER [INFERÊNCIA] | | Encargo de contas a pagar | ganlib1.prg |
| SERCON | CHAR [INFERÊNCIA] | | Indicador relacionado a "recon"/reconciliação | ganlib1.prg |
| SSEQ | NUMBER [INFERÊNCIA] | | Sequência do registro | ganlib1.prg |
| SSEQ_CAD | NUMBER [INFERÊNCIA] | | Sequência de cadastro | ganlib1.prg |
| SCPGTO | CHAR(2) [INFERÊNCIA, por analogia a TCPG_VEN] | | Condição de pagamento | ganlib1.prg |
| SCPTX | NUMBER [INFERÊNCIA] | | Taxa da condição de pagamento | ganlib1.prg |
| SCUPON | CHAR/NUMBER [INFERÊNCIA] | | Cupom fiscal vinculado | ganlib1.prg |
| SCPF_CUPOM | CHAR(11) [INFERÊNCIA] | | CPF vinculado ao cupom | ganlib1.prg |
| SCONH | CHAR/NUMBER [INFERÊNCIA] | | Número de conhecimento de frete | ganlib1.prg |
| SCID | CHAR [INFERÊNCIA] | | Código da cidade | ganlib1.prg |
| SDTEE | DATE [INFERÊNCIA] | | Data de entrada em espera/estoque | ganlib1.prg |
| SDTSAI | DATE [INFERÊNCIA] | | Data efetiva de saída | ganlib1.prg |
| SPERIODOEE | CHAR/NUMBER [INFERÊNCIA] | | Período de espera de expedição | ganlib1.prg |
| SNOME_HOTS | CHAR [INFERÊNCIA] | | Nome do hotsite/canal de origem da venda | ganlib1.prg |
| SMKTFULL | CHAR/L [INFERÊNCIA] | | Indicador de venda via Marketplace Full | ganlib1.prg |
| SSUBCOD | CHAR(1) [INFERÊNCIA, por analogia a FSUBCOD] | | Subcódigo do serviço/produto | ganlib1.prg |
| MRT_ANT | CHAR/NUMBER [INFERÊNCIA] | | Referência a registro anterior de MRT (Malha de Retenção Tributária?) | ganlib1.prg |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo Oracle (chave técnica de migração) | padrão observado em outras tabelas do consolidado |
| SNUMDO | NUMBER [INFERÊNCIA — provável variante/typo de SNUMDOC em código legado] | | Número do documento (uso pontual, ver observação) | ganlib1.prg |

### Campos atípicos (fora do padrão de prefixo S)

Estes campos aparecem literalmente como `FRSAID->CAMPO` no código-fonte mas não seguem o prefixo `S` da tabela. Confirmados por grep direto (não são erro de transcrição):

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| RMEMP | NUMBER(1) [INFERÊNCIA] | Empresa (campo legado, mesmo padrão de FRS_REM->RMEMP) — usado em `UpdLC({{frsaid->RMEMP,...}}, frsaid->snumdoc)` | gan_23f.prg:48696 |
| RNOM | CHAR [INFERÊNCIA] | Nome do cliente/destinatário (razão social), usado em `ss_gan_ext_vf.prg` junto com SCLI | ss_gan_ext_vf.prg:212 |
| RSCOD | CHAR(14) [INFERÊNCIA] | Código de produto (aparece em `ger_est.prg:240 cx := frsaid->rscod`) — possível relação de proximidade de memória/alias entre FRSAID e FRSCOMP nesse ponto do código, ou campo legado copiado | ger_est.prg |
| RSDOC / RSQTE | NUMBER [INFERÊNCIA] | Vistos apenas dentro da lista de campos únicos do grep; não foi possível confirmar contexto de uso direto separado de RSCOD | grep automatizado |
| TAB | CHAR(2) [INFERÊNCIA — provável sinônimo de STAB] | Usado em `qgconlim.prg` (`FrSaid->tab`) — provavelmente equivalente a STAB nesse contexto específico | qgconlim.prg:389,546 |
| TTIPDOC | CHAR(2) [INFERÊNCIA — provável sinônimo de STIPDOC] | Usado em `gan_467.prg:23043` junto com STIPDOC no mesmo `if` | gan_467.prg |

**Observação:** estes 6 campos atípicos precisam de validação contra o dicionário de dados Oracle real antes de reescrita — é possível que sejam sinônimos legados de colunas já existentes (TAB≈STAB, TTIPDOC≈STIPDOC) mantidos por compatibilidade, e não colunas fisicamente distintas.

### Relacionamentos
- `SEMP+SFIL+SNUMDOC+SSERIE` → **FRSCOMP** (`RSEMP+RSFIL+RSDOC+RSSERIE`) — itens da nota (1:N)
- `SEMP+SFIL+SNUMDOC+SSERIE` → **FRSOBS** (`OEMP+OFIL+ONUM+OSERIE`) — observações da nota (1:N)
- `SCHAVE_NFE` → **FNF_REF** (`CH_NFREF`, quando `ENT_SAIREF='S'`) — vínculo com devolução (1:N)
- `SEMP+SFIL+SNUMDOC+SSERIE` → **FR_NFE** (`KEYDOC_ORI`, com prefixo de tipo `S`/`C`) — controle de emissão/eventos da NFe (1:1)
- `SNUMDOC+SSERIE+SFIL` → **FTROCAS** (`RNFORI+RSERIE+RFIL`, fora do domínio) — ficha de troca associada à venda original
- `SNUMDOC+SSERIE+SFIL` (via `TDOCFAT+TSERIE_FAT+TFIL`) → **ERENT** (fora do domínio) — nota de devolução/entrada referenciando esta venda
- `SPED` → **FCPED_AT** / pedido (fora do domínio) — pedido de origem
- `SCLI` → **SCADGER** (fora do domínio) — cadastro de clientes
- `STIPDOC` → **ECADMOV** (fora do domínio) — cadastro de tipos de movimento/documento
- `STAB` → **FTABPR** (fora do domínio, inferido) — tabela de preços
- `SEMP+SFIL+SNUMDOC+SSERIE` (com prefixo `S`) → **FNF_REF** (`KEYDOC_REF`, quando `ENT_SAIREF='S'`) — referência reversa a partir de uma devolução
- Relação implícita com **FNFSERV**/**FNFCONTR** — quando a venda inclui serviço com produto (cenário "DF"), os dados de FRSAID são copiados para o cabeçalho FNFSERV (ver seção FNFSERV)

### Rotinas .prg relevantes
- ganlib3.prg (e variantes ganlib3_old.prg/ganlib3_new.prg/ganlib3_old_090926.prg — ~2000 ocorrências cada; parecem ser versões/backups do mesmo módulo de emissão de NFe) — geração e emissão da NFe de saída
- ganlib1.prg (~1995 ocorrências) — rotinas de baixa de estoque, cálculo de impostos e gravação do cabeçalho da venda
- gan_1.prg (~1759 ocorrências) — telas/fluxo de PDV, caixa e emissão de venda
- ver_media.prg — conferência de valores GAN x SAP (usa FRSAID como origem dos valores "GAN")
- qgconlim.prg — consulta/relatório de limite de crédito usando FRSAID
- gan_467.prg / gan_467_old.prg — regras de impressão/reimpressão de documento fiscal, cancelamento (`FRSAID->SCANC`)
- cancela_orm.prg — cancelamento de ORM (ordem de retirada/coleta) que reflete em FRSAID/FNFS2

### Observações / Inferências assumidas
- FRSAID é claramente a tabela "âncora" do domínio — a maioria absoluta dos ~504 matches brutos de `frsaid->` no código (125 campos únicos normalizados) confirma seu papel central.
- Muitos campos de imposto (ICMS-ST, FCP, DIFAL) são inferidos por convenção de nomenclatura brasileira e por comparação com os mesmos padrões já confirmados em FRSCOMP/ERENT no arquivo consolidado; não foram encontrados nesse documento em forma de tabela para FRSAID especificamente — a inferência de tipo/precisão é portanto de confiança moderada.
- O campo `SCANC` é fisicamente `NUMBER(38)` conforme o consolidado, mas é tratado no código como lógico (`.T./.F.`) — cuidado ao portar para um tipo BOOLEAN em um novo schema.
- Os campos atípicos (RMEMP, RNOM, RSCOD, TAB, TTIPDOC) são achados reais de grep e não invenção, mas seu propósito exato não pôde ser confirmado com 100% de certeza dentro do escopo desta análise.

---

## FRSCOMP

**Propósito de negócio:** Itens/composição das Notas Fiscais de Saída — um registro por item vendido em cada NF de FRSAID, com valores unitários, tributação detalhada por item (ICMS, ICMS-ST, IPI, PIS, COFINS, e os novos tributos da Reforma Tributária: IBS/CBS).

**Prefixo de campos:** RS (a maioria); alguns campos de imposto usam prefixo `R` isolado ou outros padrões (ver tabela).

**Chave de consulta / índice principal:** `STR(RSEMP,1) + RSFIL + STR(RSDOC,6) + RSSERIE + RSCOD` (índice 1, confirmado em `ganlib1.prg`, `ss_nfe_deolucao.prg`/`cancela_orm.prg` e no consolidado). Busca por cabeçalho completo (sem RSCOD) usa o prefixo `SEMP+SFIL+SNUMDOC+SSERIE` e itera enquanto os 4 primeiros campos batem.

### Campos — Núcleo confirmado

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| RSEMP | NUMBER(1) | provável NOT NULL (parte de chave) | Empresa | consolidado_analises_legadas.md |
| RSFIL | CHAR(2) | provável NOT NULL (parte de chave) | Filial | consolidado_analises_legadas.md |
| RSDOC | NUMBER(6) | provável NOT NULL (parte de chave) | Número do documento (= FRSAID.SNUMDOC) | consolidado_analises_legadas.md |
| RSSERIE | CHAR(2) | provável NOT NULL (parte de chave) | Série (= FRSAID.SSERIE) | consolidado_analises_legadas.md |
| RSCOD | CHAR(14) | provável NOT NULL (parte de chave) | Código do produto | consolidado_analises_legadas.md |
| RSCODAUX | CHAR(14) [INFERÊNCIA] | | Código auxiliar/alternativo do produto | grep |
| RSCODORIG | CHAR(14) [INFERÊNCIA] | | Código do produto de origem (antes de substituição) | grep |
| RSCODBENEF | CHAR [INFERÊNCIA] | | Código de benefício fiscal | grep |
| RSPED | NUMBER(7) | | Número do pedido | consolidado_analises_legadas.md |
| RSQTE | NUMBER(9,2) | | Quantidade | consolidado_analises_legadas.md |
| RSUNIT | NUMBER(12,2) | | Valor unitário | consolidado_analises_legadas.md |
| RCUST | NUMBER(12,2) | | Custo | consolidado_analises_legadas.md |
| RCUSTF | NUMBER [INFERÊNCIA] | | Custo fiscal | grep |
| RCUSTF_ORI | NUMBER [INFERÊNCIA] | | Custo fiscal de origem | grep |
| RCUST_AVP | NUMBER [INFERÊNCIA] | | Custo por avaliação de preço (AVP) | grep |
| RCUST_ORI | NUMBER [INFERÊNCIA] | | Custo de origem | grep |
| RCUSAVPORI | NUMBER [INFERÊNCIA] | | Custo AVP de origem | grep |
| RTAB | CHAR(2) [INFERÊNCIA] | | Referência à tabela de preço | grep |
| DCOD | CHAR(14) [INFERÊNCIA] | | Código de produto (variante, possivelmente de composição/kit) | grep |
| STAB | CHAR(2) [INFERÊNCIA — mesmo campo de FRSAID] | | Tabela de venda (aparece também em FRSCOMP) | grep |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo Oracle | padrão observado |

### Campos — Tributação ICMS / ICMS-ST / IPI / PIS / COFINS

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| RALIQICM | NUMBER(5,2) | Alíquota do ICMS | consolidado_analises_legadas.md |
| RALIQIPI | NUMBER(5,2) | Alíquota do IPI | consolidado_analises_legadas.md |
| RSPIS | NUMBER(5,2) | Alíquota do PIS | consolidado_analises_legadas.md |
| RSCONFINS | NUMBER(5,2) | Alíquota da COFINS | consolidado_analises_legadas.md |
| RS_ICM | NUMBER [INFERÊNCIA] | Valor do ICMS do item | grep |
| RSVR_ICMS | NUMBER [INFERÊNCIA] | Valor do ICMS (variante) | grep |
| RSVR_ICMSF | NUMBER [INFERÊNCIA] | Valor do ICMS "fiscal" (base ajustada) | grep |
| RSVR_IPI | NUMBER [INFERÊNCIA] | Valor do IPI do item | grep |
| RSVR_PIS | NUMBER [INFERÊNCIA] | Valor do PIS do item | grep |
| RSVR_COF | NUMBER [INFERÊNCIA] | Valor da COFINS do item | grep |
| RSCST_COF | CHAR(2/3) [INFERÊNCIA] | CST/CSOSN da COFINS | grep |
| RSCST_IPI | CHAR(2) [INFERÊNCIA] | CST do IPI | grep |
| RSCST_PIS | CHAR(2/3) [INFERÊNCIA] | CST/CSOSN do PIS | grep |
| RSBC_COF | NUMBER [INFERÊNCIA] | Base de cálculo da COFINS | grep |
| RSBC_PIS | NUMBER [INFERÊNCIA] | Base de cálculo do PIS | grep |
| RSBC_IPI | NUMBER [INFERÊNCIA] | Base de cálculo do IPI | grep |
| RSBC_ST | NUMBER [INFERÊNCIA] | Base de cálculo do ICMS-ST | grep |
| RSBCICMSF | NUMBER [INFERÊNCIA] | Base de cálculo do ICMS "fiscal" | grep |
| RSC_ICMST | NUMBER [INFERÊNCIA] | ICMS-ST do item (código curto) | grep |
| RSICMSRE | NUMBER [INFERÊNCIA] | ICMS retido | grep |
| RSICMSSTRE | NUMBER [INFERÊNCIA] | ICMS-ST retido | grep |
| RSREDBC_ST | NUMBER(5,2) [INFERÊNCIA] | % Redução de base de cálculo ICMS-ST | grep |
| RSRED_BC | NUMBER(5,2) [INFERÊNCIA] | % Redução de base de cálculo (ICMS geral) | grep |
| RSTALIQICM | NUMBER(5,2) [INFERÊNCIA] | Alíquota interna/total do ICMS | grep |
| RSTBCICM | NUMBER [INFERÊNCIA] | Base de cálculo total ICMS | grep |
| RSUBICM | NUMBER [INFERÊNCIA] | ICMS substituído (valor) | grep |
| RSMARG_ST | NUMBER(5,2) [INFERÊNCIA] | Margem de valor agregado (MVA) do ICMS-ST | grep |
| RSMMSST | NUMBER [INFERÊNCIA] | Margem/majoração do ICMS-ST (variante) | grep |
| RSSTGUIA | CHAR/NUMBER [INFERÊNCIA] | Número de guia de recolhimento do ICMS-ST | grep |
| RALIPI_IMP | NUMBER(5,2) [INFERÊNCIA] | Alíquota de IPI de produto importado | grep |
| RBCIPI_IMP | NUMBER [INFERÊNCIA] | Base de cálculo IPI importado | grep |
| RVLIPI_IMP | NUMBER [INFERÊNCIA] | Valor de IPI importado | grep |
| RBCEFET | NUMBER [INFERÊNCIA] | Base de cálculo efetiva (ICMS efetivo — Convênio 52) | grep |
| RBCICM_ST | NUMBER [INFERÊNCIA] | Base de cálculo ICMS-ST (variante) | grep |
| RPICMSEFET | NUMBER(5,2) [INFERÊNCIA] | % ICMS efetivo | grep |
| RVICMSEFET | NUMBER [INFERÊNCIA] | Valor do ICMS efetivo | grep |
| RREDBCEFET | NUMBER(5,2) [INFERÊNCIA] | % Redução base ICMS efetivo | grep |
| RREDICM_ST | NUMBER(5,2) [INFERÊNCIA] | % Redução base ICMS-ST | grep |
| RCODTRIB | CHAR [INFERÊNCIA] | Código de tributação | grep |
| RTRIB | CHAR [INFERÊNCIA] | Tributação (indicador geral) | grep |
| RICMSGLOSA | NUMBER [INFERÊNCIA] | ICMS glosado do item | grep |
| RCRPRESICMS | NUMBER [INFERÊNCIA] | Crédito presumido de ICMS | grep |
| CRED_ICMS | NUMBER [INFERÊNCIA] | Crédito de ICMS | grep |
| CRED_ICMST | NUMBER [INFERÊNCIA] | Crédito de ICMS-ST | grep |
| CRED_BCST | NUMBER [INFERÊNCIA] | Base de crédito ICMS-ST | grep |
| CR_ICMS_PB | NUMBER [INFERÊNCIA] | Crédito de ICMS "PB" (Paraíba? benefício específico) | grep |
| CP_VEDA_PB | NUMBER [INFERÊNCIA] | Crédito vedado (benefício "PB") | grep |
| ICM_VEDAPB | NUMBER [INFERÊNCIA] | ICMS vedado (benefício "PB") | grep |
| ICMS_ENT | NUMBER [INFERÊNCIA] | ICMS de entrada (crédito) | grep |
| ICMS_DESON | NUMBER [INFERÊNCIA] | ICMS desonerado | grep |
| ALICMSGLOS | NUMBER(5,2) [INFERÊNCIA] | Alíquota do ICMS glosado | grep |
| BCICMSTENT | NUMBER [INFERÊNCIA] | Base de cálculo ICMS-ST de entrada | grep |
| VRICMSTENT | NUMBER [INFERÊNCIA] | Valor ICMS-ST de entrada | grep |
| VICMENTRES | NUMBER [INFERÊNCIA] | ICMS de entrada residual | grep |
| VD_VICM_ES | NUMBER [INFERÊNCIA] | Valor devido ICMS estimado/estadual | grep |
| VDIFICMPVD | NUMBER [INFERÊNCIA] | Diferença de ICMS na venda | grep |
| RMERC_OR | NUMBER [INFERÊNCIA] | Valor de mercadoria de origem | grep |
| RPISCOSAI | NUMBER [INFERÊNCIA] | PIS/COFINS na saída (indicador ou valor agregado) | grep |
| RSDESPFIN | NUMBER [INFERÊNCIA] | Despesa financeira do item | grep |
| RSDESPSRV | NUMBER [INFERÊNCIA] | Despesa de serviço do item | grep |
| RSENC_UNIT | NUMBER [INFERÊNCIA] | Encargo unitário | grep |
| RSFTEMBUT | NUMBER [INFERÊNCIA] | Frete embutido no preço | grep |
| RSMEDMOVEL | NUMBER [INFERÊNCIA] | Custo médio móvel do item | grep |
| RSVBENEF | NUMBER [INFERÊNCIA] | Valor de benefício fiscal | grep |
| RSVRBONUS | NUMBER [INFERÊNCIA] | Valor de bônus | grep |
| RSVRFRETE | NUMBER [INFERÊNCIA] | Valor de frete do item | grep |
| RSVRSERV | NUMBER [INFERÊNCIA] | Valor de serviço agregado ao item | grep |
| RVRFRETCTB | NUMBER [INFERÊNCIA] | Valor de frete contábil | grep |
| RV_RF | NUMBER [INFERÊNCIA] | Valor RF (retenção fiscal?) | grep |
| RFOR_PED | CHAR(7) [INFERÊNCIA] | Fornecedor do pedido | grep |
| RFOR_PR_AV | CHAR/NUMBER [INFERÊNCIA] | Fornecedor/preço de avaliação | grep |
| RP_ADD | NUMBER [INFERÊNCIA] | Percentual adicional | grep |
| RP_GL | NUMBER [INFERÊNCIA] | Percentual "GL" (glosa?) | grep |
| RP_GP | NUMBER [INFERÊNCIA] | Percentual "GP" | grep |
| RP_OP | NUMBER [INFERÊNCIA] | Percentual de operação | grep |
| RSCLUCRO | NUMBER [INFERÊNCIA] | % Lucro (margem) | grep |
| RSRUA | CHAR [INFERÊNCIA] | Rua/localização de separação no CD | grep |
| RSBOX | CHAR [INFERÊNCIA] | Box de separação/expedição | grep |
| RSANGRIA | NUMBER [INFERÊNCIA] | Sangria (valor retirado, contexto de caixa) | grep |
| RSNOP | CHAR(5) [INFERÊNCIA] | Natureza de operação do item | grep |
| RCHAVESERV | CHAR(9) [INFERÊNCIA, por analogia a FRSERV->GCHAVESERV] | Chave de serviço vinculado | grep |
| NFCI | CHAR [INFERÊNCIA] | Indicador "Não Favorecido/Consumidor Incentivado"? código de benefício | grep |
| SBOX (não presente — ver RSBOX) | — | — | — |

### Campos — Reforma Tributária (IBS/CBS/Imposto Seletivo) — vigência 2026+

O código já contém campos para o novo modelo de tributação sobre consumo (Reforma Tributária brasileira, EC 132/2023 — implantação gradual a partir de 2026), no nível de item de venda:

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| IBSCBS_BC | NUMBER [INFERÊNCIA] | Base de cálculo conjunta IBS/CBS | grep |
| IBSCBS_CLA | CHAR [INFERÊNCIA] | Classificação tributária IBS/CBS | grep |
| IBSCBS_CST | CHAR(3) [INFERÊNCIA] | CST do IBS/CBS | grep |
| IBSMU_ALQE | NUMBER(5,2) [INFERÊNCIA] | Alíquota efetiva IBS Municipal | grep |
| IBSMU_ALQP | NUMBER(5,2) [INFERÊNCIA] | Alíquota padrão IBS Municipal | grep |
| IBSMU_PRED | NUMBER(5,2) [INFERÊNCIA] | % Redução IBS Municipal | grep |
| IBSMU_VAL | NUMBER [INFERÊNCIA] | Valor do IBS Municipal | grep |
| IBSUF_ALQE | NUMBER(5,2) [INFERÊNCIA] | Alíquota efetiva IBS Estadual | grep |
| IBSUF_ALQP | NUMBER(5,2) [INFERÊNCIA] | Alíquota padrão IBS Estadual | grep |
| IBSUF_PRED | NUMBER(5,2) [INFERÊNCIA] | % Redução IBS Estadual | grep |
| IBSUF_VAL | NUMBER [INFERÊNCIA] | Valor do IBS Estadual | grep |
| CBS_ALQE | NUMBER(5,2) [INFERÊNCIA] | Alíquota efetiva CBS | grep |
| CBS_ALQP | NUMBER(5,2) [INFERÊNCIA] | Alíquota padrão CBS | grep |
| CBS_PRED | NUMBER(5,2) [INFERÊNCIA] | % Redução CBS | grep |
| CBS_VAL | NUMBER [INFERÊNCIA] | Valor da CBS | grep |
| PBVF_ALICM | NUMBER(5,2) [INFERÊNCIA] | "PBVF" — provável parâmetro de transição ICMS (período de convivência) — alíquota | grep |
| PBVF_ALST | NUMBER(5,2) [INFERÊNCIA] | PBVF — alíquota ST | grep |
| PBVF_BCICM | NUMBER [INFERÊNCIA] | PBVF — base de cálculo ICMS | grep |
| PBVF_BCST | NUMBER [INFERÊNCIA] | PBVF — base de cálculo ST | grep |
| PBVF_MVAST | NUMBER(5,2) [INFERÊNCIA] | PBVF — MVA do ST | grep |
| PBVF_RBCST | NUMBER [INFERÊNCIA] | PBVF — base reduzida ST | grep |
| PBVF_VRICM | NUMBER [INFERÊNCIA] | PBVF — valor ICMS | grep |
| PBVF_VRST | NUMBER [INFERÊNCIA] | PBVF — valor ST | grep |
| REPB_ALICM | NUMBER(5,2) [INFERÊNCIA] | Variante de PBVF (mesma família) — alíquota ICMS | grep |
| REPB_ALST | NUMBER(5,2) [INFERÊNCIA] | Variante — alíquota ST | grep |
| REPB_BCICM | NUMBER [INFERÊNCIA] | Variante — base ICMS | grep |
| REPB_BCST | NUMBER [INFERÊNCIA] | Variante — base ST | grep |
| REPB_MVAST | NUMBER(5,2) [INFERÊNCIA] | Variante — MVA ST | grep |
| REPB_RBCST | NUMBER [INFERÊNCIA] | Variante — base reduzida ST | grep |
| REPB_VRICM | NUMBER [INFERÊNCIA] | Variante — valor ICMS | grep |
| REPB_VRST | NUMBER [INFERÊNCIA] | Variante — valor ST | grep |
| RSAN_ALST | NUMBER(5,2) [INFERÊNCIA] | Grupo "RSAN" (mesma estrutura ST, outro contexto/UF) — alíquota ST | grep |
| RSAN_ALSTS | NUMBER(5,2) [INFERÊNCIA] | RSAN — alíquota ST (simplificado?) | grep |
| RSAN_BCST | NUMBER [INFERÊNCIA] | RSAN — base ST | grep |
| RSAN_BCSTS | NUMBER [INFERÊNCIA] | RSAN — base ST (simplificado) | grep |
| RSAN_MVAST | NUMBER(5,2) [INFERÊNCIA] | RSAN — MVA ST | grep |
| RSAN_RBCST | NUMBER [INFERÊNCIA] | RSAN — base reduzida ST | grep |
| RSAN_VRST | NUMBER [INFERÊNCIA] | RSAN — valor ST | grep |
| RSAN_VRSTS | NUMBER [INFERÊNCIA] | RSAN — valor ST (simplificado) | grep |
| RSANMVASTS | NUMBER(5,2) [INFERÊNCIA] | RSAN — MVA ST (simplificado) | grep |
| RSANRBCSTS | NUMBER [INFERÊNCIA] | RSAN — base reduzida ST (simplificado) | grep |
| ALIQ_DIFAL | NUMBER(5,2) [INFERÊNCIA] | Alíquota do DIFAL | grep |
| FCP_DIFAL | NUMBER [INFERÊNCIA] | Valor de FCP sobre DIFAL (também em FRSAID) | grep |
| VRDIFAL | NUMBER [INFERÊNCIA] | Valor do DIFAL | grep |
| BCFCP / BCFCPST / BCFCPSTRET | NUMBER [INFERÊNCIA] | Bases de cálculo FCP / FCP-ST / FCP-ST retido no item | grep |
| PFCP / PFCPST / PFCPSTRET | NUMBER(5,2) [INFERÊNCIA] | Alíquotas percentuais FCP / FCP-ST / FCP-ST retido | grep |
| VFALFEEF / BCFEEF / ALFEEF / FEEFLIGADO / VFBCFEEF / VFVRFEEF / VFICMSFEEF / VFSTFEEF / VRFEEF / VRICMSFEEF / VRSTFEEF | NUMBER/CHAR [INFERÊNCIA] | Família "FEEF" — Fundo Estadual de Equilíbrio Fiscal (RJ): alíquota, base e valores do adicional FEEF | grep |
| P_BCUFDEST / P_PFCPUFDE / P_PICMPART / P_PICMSINT / P_PICMSUFD | NUMBER(5,2) [INFERÊNCIA] | Percentuais para partilha ICMS interestadual (EC 87/2015): base UF destino, FCP UF destino, partilha ICMS, alíquota interna, ICMS UF destino | grep |
| P_VFCPUFDE / P_VICMSUFD / P_VICMSUFR | NUMBER [INFERÊNCIA] | Valores correspondentes de partilha (FCP UF destino, ICMS UF destino, ICMS UF remetente) | grep |
| PRCCRGTRIB / VRCRGTRIB | NUMBER [INFERÊNCIA] | % e valor da "Carga Tributária" (informação ao consumidor, Lei da Transparência 12.741/2012) | grep |
| VRFECOP_AT | NUMBER [INFERÊNCIA] | Valor do FECOP (Fundo Estadual de Combate à Pobreza) atual | grep |
| VR_CARGALI | NUMBER [INFERÊNCIA] | Valor "carga livre" (indicador tributário) | grep |

### Relacionamentos
- `RSEMP+RSFIL+RSDOC+RSSERIE` → **FRSAID** (`SEMP+SFIL+SNUMDOC+SSERIE`) — item pertence ao cabeçalho (N:1)
- `RSCOD` → **produto** (fora do domínio, tabela de cadastro de itens, ex. `SPRODU`/`MAT`) — código do produto
- `RCHAVESERV` → **FRSERV** (`GCHAVESERV`, fora do domínio) — vínculo com serviço vendido junto ao produto
- `RSPED` → **FCPED_AT** (fora do domínio) — pedido de origem do item

### Rotinas .prg relevantes
- ganlib1.prg (~2049 ocorrências) — cálculo de impostos por item, gravação da composição da venda
- ganlib3.prg (e variantes ~680-684 ocorrências cada) — geração do XML da NFe (itens/`det`)
- gan_1.prg (~635 ocorrências) — telas de PDV/composição de item
- ajusta_nfe_tz.prg — ajustes pós-emissão em campos fiscais de FRSCOMP (fuso horário/tributos)
- corretor_nfe.prg — correção de dados fiscais de NFe já emitidas

### Observações / Inferências assumidas
- FRSCOMP concentra a maior densidade de campos tributários "técnicos" do domínio (184 campos únicos). A grande maioria (>140) não está documentada no arquivo consolidado e foi inferida por convenção de nomenclatura fiscal brasileira amplamente padronizada (BC=base de cálculo, ALQ/ALIQ=alíquota, VR/VAL=valor, ST=substituição tributária, CST=código de situação tributária).
- A presença maciça de campos IBS/CBS confirma que este código já foi adaptado para a Reforma Tributária (EC 132/2023), coerente com a data do sistema em 2026.
- Vários grupos de campos parecem ser variantes regionais/estaduais do mesmo cálculo (ex.: PBVF_* e REPB_* têm estrutura idêntica — possivelmente PBVF = "Paraíba" e REPB = "Regime Especial PB" ou two different states' ST convênios). Não foi possível confirmar com certeza o significado exato das siglas PBVF/REPB/RSAN/FEEF sem checar comentários específicos linha a linha — marcado como inferência de baixa confiança.

---

## FR_NFE

**Propósito de negócio:** Tabela de controle/rastreamento do ciclo de vida da NFe (Nota Fiscal Eletrônica) — envio, autorização, cancelamento, inutilização e contingência — para documentos de saída e entrada. Funciona como um "livro de eventos" da NFe, separado do cabeçalho comercial (FRSAID/ERENT).

**Prefixo de campos:** sem prefixo fixo (nomes descritivos completos, ex. `PROTOCOLO`, `STATUS`, `CHAVE_NF`).

**Chave de consulta / índice principal:** Índice 1 = `ENT_SAI + KEYDOC_ORI`, com `KEYDOC_ORI` formatado como `STR(SEMP,1)+SFIL+STR(SNUMDOC,6)+SSERIE` e prefixo de tipo de documento observado como `"S"` (venda) ou `"C"` (uso não totalmente esclarecido — possivelmente "Cancelamento" ou outra classificação de origem) antes da chave. Índice 2 = `CHAVE_NF` (chave de acesso NFe, 44 posições) — inferido pelo padrão de uso em `corretor_nfe.prg`/`ss_gan_nfe2.prg` (`DbSetOrder(2)`).

### Campos

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| CHAVE_NF | VARCHAR2(44) | Chave de acesso da NFe | consolidado_analises_legadas.md |
| KEYDOC_ORI | VARCHAR2(15) | Chave do documento de origem (SEMP+SFIL+SNUMDOC+SSERIE) | consolidado_analises_legadas.md |
| ENT_SAI | CHAR(1) | Tipo de operação: E=Entrada, S=Saída (também usado com valores "S"/"C" como prefixo de busca) | consolidado_analises_legadas.md |
| CHAVORI_NF | VARCHAR2(44) [INFERÊNCIA] | Chave NFe de origem (quando este registro referencia outra NFe original) | grep |
| CHAVREF_NF | VARCHAR2(44) [INFERÊNCIA] | Chave NFe referenciada | grep |
| CHAVE_INUT | VARCHAR2 [INFERÊNCIA] | Chave de inutilização de numeração | grep |
| ARQUIVO | VARCHAR2 [INFERÊNCIA] | Nome do arquivo XML gerado/processado | grep |
| CSTAT | VARCHAR2(4) | Código de status retornado pela SEFAZ | consolidado_analises_legadas.md (por analogia a FRSAID) |
| CSTAT_CANC | VARCHAR2(4) [INFERÊNCIA] | Código de status do cancelamento | grep |
| CSTAT_INUT | VARCHAR2(4) [INFERÊNCIA] | Código de status da inutilização | grep |
| STATUS | CHAR(1) [INFERÊNCIA] | Status geral do processamento da NFe | grep |
| STAT_CANC | CHAR(1) [INFERÊNCIA] | Status do processo de cancelamento | grep |
| STAT_INUT | CHAR(1) [INFERÊNCIA] | Status do processo de inutilização | grep |
| DATA_ENV | DATE [INFERÊNCIA] | Data de envio para SEFAZ | grep |
| HORA_ENV | CHAR/DATETIME [INFERÊNCIA] | Hora de envio | grep |
| DATA_PROC | DATE [INFERÊNCIA] | Data de processamento | grep |
| HORA_PROC | CHAR/DATETIME [INFERÊNCIA] | Hora de processamento | grep |
| DATA_RET | DATE [INFERÊNCIA] | Data de retorno da SEFAZ | grep |
| HORA_RET | CHAR/DATETIME [INFERÊNCIA] | Hora de retorno | grep |
| DTENV_CANC / HRENV_CANC | DATE/CHAR [INFERÊNCIA] | Data/hora de envio do cancelamento | grep |
| DTPRC_CANC / HRPRC_CANC | DATE/CHAR [INFERÊNCIA] | Data/hora de processamento do cancelamento | grep |
| DTRET_CANC / HRRET_CANC | DATE/CHAR [INFERÊNCIA] | Data/hora de retorno do cancelamento | grep |
| DTENV_INUT / HRENV_INUT | DATE/CHAR [INFERÊNCIA] | Data/hora de envio da inutilização | grep |
| DTPRC_INUT / HRPRC_INUT | DATE/CHAR [INFERÊNCIA] | Data/hora de processamento da inutilização | grep |
| DTRET_INUT / HRRET_INUT | DATE/CHAR [INFERÊNCIA] | Data/hora de retorno da inutilização | grep |
| DTIMPR_DOC / HRIMPR_DOC | DATE/CHAR [INFERÊNCIA] | Data/hora de impressão do DANFE | grep |
| DTPRC_CONT | DATE [INFERÊNCIA] | Data de processamento em contingência | grep |
| PROTOCOLO | VARCHAR2(20) [INFERÊNCIA] | Número do protocolo de autorização | grep |
| PROT_CANC | VARCHAR2(20) [INFERÊNCIA] | Número do protocolo de cancelamento | grep |
| PROT_INUT | VARCHAR2(20) [INFERÊNCIA] | Número do protocolo de inutilização | grep |
| DIGEST_V | VARCHAR2 [INFERÊNCIA] | Digest value do XML | grep |
| MOTIVO | VARCHAR2(255) [INFERÊNCIA] | Motivo/descrição do status | grep |
| MOTIVOCANC | VARCHAR2(255) [INFERÊNCIA] | Motivo do cancelamento | grep |
| MOTIVOINUT | VARCHAR2(255) [INFERÊNCIA] | Motivo da inutilização | grep |
| JUST_CANC | VARCHAR2(255) [INFERÊNCIA] | Justificativa do cancelamento | grep |
| EMISSAO | CHAR(1) [INFERÊNCIA] | Tipo de emissão (normal/contingência) | grep |
| EMISSAOVIA | CHAR [INFERÊNCIA] | Via de emissão (canal) | grep |
| FILIAL | CHAR(2) [INFERÊNCIA] | Filial emitente | grep |
| PEDIDO | NUMBER(7) [INFERÊNCIA] | Pedido de origem | grep |
| TABELA | CHAR(2) [INFERÊNCIA] | Tabela de venda | grep |
| TIPODOC | CHAR(2) [INFERÊNCIA] | Tipo de documento | grep |
| VENDEDOR | CHAR(7) [INFERÊNCIA] | Vendedor | grep |
| USREMIT | CHAR(10) [INFERÊNCIA] | Usuário que emitiu | grep |
| ULTIMAOBS | VARCHAR2 [INFERÊNCIA] | Última observação/log de erro registrado | grep |
| IP_MFE | VARCHAR2(15) [INFERÊNCIA] | IP do MFE (Módulo Fiscal Eletrônico) — contexto SAT/CFe | grep |
| MOVTOPONTE | CHAR/L [INFERÊNCIA] | Indicador de movimento de "ponte" (integração) | grep |

### Relacionamentos
- `ENT_SAI + KEYDOC_ORI` → **FRSAID** (quando `ENT_SAI` indica venda) ou **ERENT** (quando indica entrada) — controle de eventos do documento comercial
- `CHAVE_NF` → **FNF_REF** (`CH_NFREF`) — vínculo com nota referenciada em devoluções
- `KEYDOC_ORI + ENT_SAI` → **FR_NFE_TMP** — espelhamento para rotinas de monitoramento (`fr_nfe_tmp->(ENT_SAI+KEYDOC_ORI+ULTIMAOBS)`)

### Rotinas .prg relevantes
- ganlib3.prg (e variantes, ~382 ocorrências cada) — núcleo de emissão/consulta de eventos NFe
- ss_gan_nfe2.prg (~321 ocorrências) — tela de emissão/monitoramento de NFe
- corretor_nfe.prg (~206 ocorrências) — correção manual de registros de NFe com problema
- monitornfe.prg / jrg_monitornfe.prg — monitor de status de NFe (usa FR_NFE_TMP como espelho local)

### Observações / Inferências assumidas
- O caractere usado como prefixo da chave no índice 1 varia entre `"S"` e `"C"` conforme o call site — não foi possível confirmar com certeza absoluta o significado de `"C"` (possivelmente relacionado a cancelamento/complemento ou a um terceiro tipo de origem, como serviço). Recomenda-se validar via consulta direta ao Oracle (`SELECT DISTINCT ENT_SAI FROM FR_NFE`) antes de qualquer reescrita.
- Quase todos os campos de data/hora e status vieram exclusivamente de grep — a tipagem exata (CHAR vs DATE para as datas, por exemplo, já que xHarbour armazena datas como DATE nativo mas muitos sistemas legados usam CHAR "AAAAMMDD") não pôde ser confirmada sem inspecionar a definição de estrutura (`DbCreate`) da tabela real, que não foi localizada no código (indício de que FR_NFE é tabela Oracle nativa, criada fora do escopo dos `.prg`).

---

## FR_NFE_TMP [TABELA TEMPORÁRIA]

**Propósito de negócio:** Espelho local (DBF temporário) da tabela FR_NFE, criado dinamicamente pelas rotinas de monitoramento de NFe para permitir navegação/filtro rápido em tela sem sobrecarregar consultas diretas ao Oracle. **Não é uma tabela Oracle persistente.**

**Prefixo de campos:** idêntico ao de FR_NFE (mesmos nomes de campo — é um "recorte" de FR_NFE).

**Chave de consulta / índice principal:** não há `DbSetOrder`/`DbSeek` fixo documentado além de comparações via `ENT_SAI+KEYDOC_ORI` (espelhando o índice 1 de FR_NFE).

### Evidência de criação como tabela temporária
```
corretor_nfe.prg:87:      DbCreate( cArqtmp , aCampos, "DBFCDX", .T., "fr_nfe_tmp" )
jrg_monitornfe.prg:1697:  DbCreate( cArqtmp , aCampos, "DBFCDX", .T., "fr_nfe_tmp" )
jrg_monitornfe.prg:1699:  Use &cArqtmp Alias fr_nfe_tmp Exclusive
monitornfe.prg:1684-1686: (idêntico)
ss_gan_nfe2.prg:98:       DbCreate( cArqtmp , aCampos, "DBFCDX", .T., "fr_nfe_tmp" )
```
`cArqtmp` é um nome de arquivo gerado dinamicamente (temporário), e o array `aCampos` (estrutura de campos) é montado em tempo de execução — provavelmente copiando a estrutura de FR_NFE via `DbStruct()`. Isso explica por que a lista de campos de FR_NFE_TMP é um subconjunto (50 de 54) dos campos de FR_NFE.

### Campos
Mesma lista de FR_NFE, exceto pelos campos abaixo que **não aparecem** em FR_NFE_TMP: `CHAVORI_NF`, `CHAVREF_NF`, `PEDIDO`(presente), `TABELA`(presente) — na prática a diferença observada foi:
- Campos presentes **apenas** em FR_NFE_TMP (não vistos em FR_NFE dentro da amostra de grep): `EHPRIME`, `NOMCLI`, `NRO_CAIXA`, `NRO_CFE`, `NUMERONF`, `SERIE_SAT` — sugerindo que a versão "TMP" usada por `monitornfe.prg`/`jrg_monitornfe.prg` foi estendida com campos de contexto de PDV/SAT-CFe (`NRO_CAIXA`, `NRO_CFE`, `SERIE_SAT`) não presentes na FR_NFE Oracle original.

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| EHPRIME | L/CHAR [INFERÊNCIA] | Indicador "é FastPrime" (linha de negócio/produto) | jrg_monitornfe.prg |
| NOMCLI | CHAR [INFERÊNCIA] | Nome do cliente (desnormalizado para exibição em tela) | jrg_monitornfe.prg |
| NRO_CAIXA | NUMBER [INFERÊNCIA] | Número do caixa (contexto PDV/SAT) | jrg_monitornfe.prg |
| NRO_CFE | NUMBER [INFERÊNCIA] | Número do CFe-SAT | jrg_monitornfe.prg |
| NUMERONF | NUMBER [INFERÊNCIA] | Número da NF (desnormalizado) | jrg_monitornfe.prg |
| SERIE_SAT | CHAR [INFERÊNCIA] | Série do equipamento SAT | jrg_monitornfe.prg |

*(Demais ~44 campos idênticos aos de FR_NFE — ver seção FR_NFE acima.)*

### Relacionamentos
- Espelha **FR_NFE** por `ENT_SAI+KEYDOC_ORI` (mesma estrutura de chave)

### Rotinas .prg relevantes
- jrg_monitornfe.prg / monitornfe.prg — telas de monitoramento de status de NFe (cria e consome o DBF temporário)
- corretor_nfe.prg — ferramenta de correção manual, usa o mesmo padrão de DBF temporário
- ss_gan_nfe2.prg — variante da tela de emissão/monitoramento

### Observações / Inferências assumidas
- **Não deve ser modelada como tabela no novo schema Oracle** — é um artefato de UI/performance do sistema legado (DBF local por sessão). Em uma reescrita, seu papel é substituído naturalmente por uma consulta/cache em memória ou uma view materializada, se necessário.

---

## FNFSERV

**Propósito de negócio:** Cabeçalho unificado de Nota Fiscal de Serviço Eletrônica (NFSe) e, quando aplicável, também de NFe de serviço (modelo 55) — usado tanto para serviços "puros" (garantia estendida, seguros, instalação) quanto para serviços vinculados a um produto vendido (FRSAID). É o equivalente de FRSAID para o domínio de serviços.

**Prefixo de campos:** F

**Chave de consulta / índice principal:** `FEMP + FFIL + FNF + FSERIE` (índice 1). Índice 4 confirmado por uso em código: `STR(nemp,1)+cfil+STR(nRps,6)` — busca por RPS (Recibo Provisório de Serviço) via empresa+filial+número.

### Campos

| Campo | Tipo | Tamanho | Descrição | Fonte |
|---|---|---|---|---|
| FEMP | NUMBER | 1 | Empresa (chave) | consolidado_analises_legadas.md |
| FFIL | CHAR | 2 | Filial (chave) | consolidado_analises_legadas.md |
| FNF | NUMBER | 6 | Número da nota / número do RPS | consolidado_analises_legadas.md |
| FSERIE | CHAR | 2 | Série da nota / série do RPS | consolidado_analises_legadas.md |
| FSERIENFE | CHAR [INFERÊNCIA] | | Série da NFe (quando FTIPO_DOC='D') | grep |
| FSERIENFEC | CHAR [INFERÊNCIA] | | Série da NFe de cancelamento | grep |
| FSERIE_NFE | CHAR(3) [INFERÊNCIA, por analogia a FRSAID.SSERIE_NFE] | | Série NFe formato SEFAZ | grep |
| FNFDT | DATE | 8 | Data de emissão | consolidado_analises_legadas.md |
| FTIPDOC | CHAR | 2 | Tipo de documento fiscal | consolidado_analises_legadas.md |
| FSUBCOD | CHAR | 1 | Subcódigo do serviço | consolidado_analises_legadas.md |
| FCLI | CHAR | 6 | Cliente (origem: FRSERV->GCLI) | consolidado_analises_legadas.md |
| FVR | NUMBER | 13,2 | Valor total | consolidado_analises_legadas.md |
| FVRTOT | NUMBER [INFERÊNCIA] | | Valor total (variante/duplicado de FVR) | grep |
| FVRISS | NUMBER [INFERÊNCIA] | | Valor do ISS | grep |
| FVR_COF | NUMBER [INFERÊNCIA] | | Valor da COFINS | grep |
| FVR_PIS | NUMBER [INFERÊNCIA] | | Valor do PIS | grep |
| FVL_ENC | NUMBER [INFERÊNCIA] | | Valor de encargo | grep |
| FISS | NUMBER(5,2) [INFERÊNCIA, exemplo prático mostra FISS=5.00] | | Alíquota do ISS | consolidado_analises_legadas.md (exemplo prático) |
| FISSRET | NUMBER(5,2) [INFERÊNCIA] | | Alíquota/indicador de ISS retido | grep |
| FPIS | NUMBER(5,2) [INFERÊNCIA, exemplo prático FPIS=1.65] | | Alíquota do PIS | consolidado_analises_legadas.md |
| FCOFINS | NUMBER(5,2) [INFERÊNCIA, exemplo prático FCOFINS=7.60] | | Alíquota da COFINS | consolidado_analises_legadas.md |
| FBC_PIS | NUMBER [INFERÊNCIA] | | Base de cálculo do PIS | grep |
| FBC_COF | NUMBER [INFERÊNCIA] | | Base de cálculo da COFINS | grep |
| FALIQIRR | NUMBER(5,2) | | Alíquota de IRRF | consolidado_analises_legadas.md |
| FIRRF | NUMBER(13,2) | | Valor de IRRF retido | consolidado_analises_legadas.md |
| FALIQISSRT | NUMBER(5,2) [INFERÊNCIA] | | Alíquota de ISS retido na fonte | grep |
| FIDATRIB | CHAR [INFERÊNCIA] | | Identificador de tributação | grep |
| **FNFE** | NUMBER | 9 | Número da NFSe autorizada pela prefeitura | consolidado_analises_legadas.md |
| FNFE_CANC | NUMBER | 9 | Número da NFSe cancelada | consolidado_analises_legadas.md |
| **NFSEORIG** | CHAR | 15 | Número original da NFSe (pode ter mais de 9 dígitos) | consolidado_analises_legadas.md |
| **VERINFSE** | CHAR | 50 | Código de verificação da NFSe | consolidado_analises_legadas.md |
| **PROCOTOL** | CHAR | 20 | Número do protocolo de autorização | consolidado_analises_legadas.md |
| **SITUACAO** | CHAR | 255 | Status e motivo da resposta (cStat + xMotivo) | consolidado_analises_legadas.md |
| **FSTATUS** | CHAR | 1 | Status: 0=Pendente, 1=Processando, 2=Concluído/Autorizado, 3/6=Cancelamento solicitado, 7=Cancelado | consolidado_analises_legadas.md |
| **ENVIADO** | LOGICAL | 1 | Indica se foi enviado para processamento | consolidado_analises_legadas.md |
| FCHAVE_NFE | VARCHAR2(44) [INFERÊNCIA, por analogia a SCHAVE_NFE] | | Chave de acesso da NFe (quando FTIPO_DOC='D') | grep, seção 12 do doc fonte ("Atualiza FNFSERV->FCHAVE_NFE") |
| FCHAVE_SAP | VARCHAR2 [INFERÊNCIA] | | Chave de referência no SAP | grep |
| FDTREQC | DATE | 8 | Data de requisição de cancelamento | consolidado_analises_legadas.md |
| FDTCANC | DATE | 8 | Data efetiva do cancelamento | consolidado_analises_legadas.md |
| FDTEMISNFE | DATE [INFERÊNCIA] | | Data de emissão da NFe (quando aplicável) | grep |
| FDTENV | DATE [INFERÊNCIA] | | Data de envio | grep |
| FCANCEL | LOGICAL | 1 | Indicador de cancelamento | consolidado_analises_legadas.md |
| FCANCFORAP | L/CHAR [INFERÊNCIA] | | Cancelamento fora do prazo | grep |
| **FTIPO_DOC** | CHAR | 1 | D=NFe, S=NFSe, L=Lote, I=Impressão | consolidado_analises_legadas.md |
| **FEMIT_NFE** | LOGICAL | 1 | Indica se emite como NFe ou NFSe | consolidado_analises_legadas.md |
| FFLAGCTB | CHAR | 1 | Flag de contabilização | consolidado_analises_legadas.md |
| FFINNFE | CHAR [INFERÊNCIA] | | Finalidade da NFe | grep |
| FMOTIV | VARCHAR2 [INFERÊNCIA] | | Motivo (status/cancelamento) | grep |
| FNOP | CHAR(5) [INFERÊNCIA] | | Natureza da operação (usado no exemplo prático como CFOP "5933") | consolidado_analises_legadas.md |
| FTAB | CHAR(2) [INFERÊNCIA] | | Tabela de preço/venda | grep |
| FTIPOSRV | CHAR [INFERÊNCIA] | | Tipo de serviço | grep |
| FCODSERV | CHAR(2) [INFERÊNCIA, por analogia a FRSERV->GCODS] | | Código do tipo de serviço | grep |
| FCPGTO | CHAR(2) [INFERÊNCIA] | | Condição de pagamento | grep |
| FDET / FDET1 / FDET2 / FDET3 / FDET4 | VARCHAR2 [INFERÊNCIA] | | Campos de detalhamento/descrição adicional (múltiplas linhas) | grep |
| FHORANFE | CHAR/DATETIME [INFERÊNCIA] | | Hora de emissão da NFe | grep |
| FHORANFEC | CHAR/DATETIME [INFERÊNCIA] | | Hora de cancelamento da NFe | grep |
| FHORARPS | CHAR/DATETIME [INFERÊNCIA] | | Hora de emissão do RPS | grep |
| FUSER | CHAR(10) [INFERÊNCIA] | | Usuário que criou/emitiu | grep |
| FUSERC | CHAR(10) [INFERÊNCIA] | | Usuário que cancelou | grep |
| ITEMLISTA | CHAR/NUMBER [INFERÊNCIA] | | Item da lista de serviços (LC 116) | grep |
| SFINNFE | CHAR [INFERÊNCIA — mesma semântica de FFINNFE, possível duplicidade legada] | | Finalidade NFe (variante) | grep |
| VDA_CERTIF | CHAR/NUMBER [INFERÊNCIA] | | Certificado de venda vinculado (cancelamento) | grep |
| VDA_DTCANC | DATE | | Data de cancelamento (contexto "venda") | consolidado_analises_legadas.md |
| VDA_FILCAN | CHAR(2) | | Filial de cancelamento | consolidado_analises_legadas.md |
| VDA_USRCAN | CHAR(10) | | Usuário de cancelamento | consolidado_analises_legadas.md |
| SR_RECNO | NUMBER(15) | | RecNo Oracle | grep |

### Campos — Reforma Tributária (IBS/CBS) sobre serviços

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| CBSCPRSALQ / CBSCPR_VAL | NUMBER [INFERÊNCIA] | Alíquota/valor CBS "CPR" (crédito presumido?) | grep |
| CBSD_VAL | NUMBER [INFERÊNCIA] | Valor CBS "diferido"/devido | grep |
| CBSR_ALQE / CBSR_VAL | NUMBER [INFERÊNCIA] | Alíquota efetiva/valor CBS "reduzido" | grep |
| CBS_ALQE / CBS_ALQP / CBS_PDIF / CBS_PRED / CBS_VAL | NUMBER [INFERÊNCIA] | CBS: alíquota efetiva, padrão, % diferimento, % redução, valor | grep |
| IBSCBS_BC / IBSCBS_CLA / IBSCBS_CST | NUMBER/CHAR [INFERÊNCIA] | Base, classificação e CST conjunto IBS/CBS | grep |
| IBSCPRSALQ / IBSCPR_VAL | NUMBER [INFERÊNCIA] | Alíquota/valor IBS "CPR" | grep |
| IBSMUD_VAL / IBSMURALQE / IBSMUR_VAL | NUMBER [INFERÊNCIA] | Valores/alíquota IBS Municipal (diferido/reduzido) | grep |
| IBSMU_ALQE / IBSMU_ALQP / IBSMU_PDIF / IBSMU_PRED / IBSMU_VAL | NUMBER [INFERÊNCIA] | IBS Municipal: alíquota efetiva, padrão, % diferimento, % redução, valor | grep |
| IBSUFD_VAL / IBSUFRALQE / IBSUFR_VAL | NUMBER [INFERÊNCIA] | Valores/alíquota IBS Estadual (diferido/reduzido) | grep |
| IBSUF_ALQE / IBSUF_ALQP / IBSUF_PDIF / IBSUF_PRED / IBSUF_VAL | NUMBER [INFERÊNCIA] | IBS Estadual: alíquota efetiva, padrão, % diferimento, % redução, valor | grep |

### Relacionamentos
- `FEMP+FFIL+FNF+FSERIE` → **FNFSCOMP** (`NEMP+NFIL+NNF+NSERIE`) — itens/composição da nota de serviço (1:N)
- `FCLI` → **FRSERV** (`GCLI`) — origem: serviço vendido
- `FEMP+FFIL+FNF+FSERIE` → **FNFCONTR** (`NEMP+NFIL+NNF+NSERIE`) — tabela de controle/vínculo com o certificado de serviço (`NCHAVESRV = FRSERV->GCHAVESERV`)
- Quando o serviço é vinculado a produto (cenário "DF"): **FRSAID** é referenciada e seus dados copiados para o cabeçalho (função `Posiciona_dados_NF_Saida`)
- `FCLI` → **SCADGER** (fora do domínio) — cadastro de cliente
- `FTIPDOC` → **ECADMOV** (fora do domínio) — cadastro de tipo de documento

### Rotinas .prg relevantes
- ganlib2.prg (~340 ocorrências) — geração/atualização de NFSe, retorno Neogrid (`RetornoNFSeNormal()`)
- lib_nfse.prg (~224 ocorrências) — biblioteca de emissão de NFSe
- gan_467.prg / gan_467_old.prg (~132 cada) — regras de cancelamento/reimpressão
- manut_rps.prg — manutenção manual de RPS/NFSe
- ganlib4.prg — função `RetornoNFSeNormal()` (linhas ~67607-67868 conforme documentação fonte), processa XML de retorno Neogrid
- caixa_lib.prg — função `GeraNFServ_Automatico()` → `GeraNotaServ_Frserv()`, geração automática a partir de FRSERV

### Observações / Inferências assumidas
- FNFSERV serve dois modelos fiscais diferentes (NFe modelo 55 e NFSe) através do campo `FTIPO_DOC`, o que explica a coexistência de campos de chave NFe (`FCHAVE_NFE`) e campos de protocolo/verificação de prefeitura (`VERINFSE`, `PROCOTOL`) na mesma tabela.
- A tabela é usada por integração com **Neogrid** (RPS/NFSe) — os nomes de variáveis do XML de retorno (`nRPS`, `nSerieRPS`, `nNFSe`, `cVerificaNFSe`, `nProt`, `cStat`, `xMotivo`) mapeiam diretamente para campos aqui documentados, conforme consolidado.

---

## FNFSCOMP

**Propósito de negócio:** Itens/composição da Nota Fiscal de Serviço (FNFSERV) — um registro por serviço/item dentro da nota, com descrição, quantidade, valor e tributos (ISS, PIS, COFINS).

**Prefixo de campos:** N

**Chave de consulta / índice principal:** `NEMP + NFIL + NNF + NSERIE` (+ `NITEM` para granularidade de item) — confirmado por `fnfscomp->(DbSetOrder(1), DbSeek(STR(fnfserv->FEMP,1)+fnfserv->FFIL+STR(fnfserv->FNF,6)+fnfserv->FSERIE))`.

### Campos

| Campo | Tipo | Tamanho | Descrição | Fonte |
|---|---|---|---|---|
| NEMP | NUMBER | 1 | Empresa (chave) | consolidado_analises_legadas.md |
| NFIL | CHAR | 2 | Filial (chave) | consolidado_analises_legadas.md |
| NNF | NUMBER | 6 | Número da nota (chave, = FNFSERV.FNF) | consolidado_analises_legadas.md |
| NSERIE | CHAR | 2 | Série (chave, = FNFSERV.FSERIE) | consolidado_analises_legadas.md |
| NITEM | NUMBER | 3 | Número do item | consolidado_analises_legadas.md |
| NDESC | CHAR | 60 | Descrição do serviço | consolidado_analises_legadas.md |
| NCOD | CHAR(14) [INFERÊNCIA, por analogia a RSCOD] | | Código do serviço/produto associado | grep |
| NVRUNIT | NUMBER | 13,2 | Valor unitário | consolidado_analises_legadas.md |
| NVRTOT | NUMBER | 13,2 | Valor total do item | consolidado_analises_legadas.md |
| NQTE (NQTD no consolidado) | NUMBER | 9,2 | Quantidade | consolidado_analises_legadas.md |
| NUNID | CHAR [INFERÊNCIA] | | Unidade de medida | grep |
| NUNIT | NUMBER [INFERÊNCIA — possível duplicidade com NVRUNIT] | | Valor unitário (variante) | grep |
| NVRDED_ISS | NUMBER | 13,2 | Valor de dedução da base de ISS | consolidado_analises_legadas.md |
| NOBSDEDISS | VARCHAR2 [INFERÊNCIA] | | Observação sobre a dedução de ISS | grep |
| NBC_PIS | NUMBER [INFERÊNCIA] | | Base de cálculo do PIS do item | grep |
| NBC_COF | NUMBER [INFERÊNCIA] | | Base de cálculo da COFINS do item | grep |
| NVR_PIS | NUMBER [INFERÊNCIA] | | Valor do PIS do item | grep |
| NVR_COF | NUMBER [INFERÊNCIA] | | Valor da COFINS do item | grep |
| NVR_ISS | NUMBER [INFERÊNCIA, exemplo prático NVR_ISS=5.00] | | Valor do ISS do item | consolidado_analises_legadas.md |
| NVL_ENC | NUMBER [INFERÊNCIA] | | Valor de encargo do item | grep |
| NNFDT | DATE [INFERÊNCIA] | | Data da nota (desnormalizado) | grep |
| NSTATUS | CHAR | 1 | Status do item (C=Cancelado) | consolidado_analises_legadas.md |

### Relacionamentos
- `NEMP+NFIL+NNF+NSERIE` → **FNFSERV** (`FEMP+FFIL+FNF+FSERIE`) — item pertence ao cabeçalho (N:1)
- `NCOD` → produto/serviço (fora do domínio)

### Rotinas .prg relevantes
- lib_serv.prg (~35 ocorrências) — biblioteca de serviços
- gan_467.prg / gan_467_old.prg (~28 cada) — regras de negócio de serviço
- ganlib2.prg (~24 ocorrências) — geração de NFSe/composição
- ganlib1.prg (~23 ocorrências)
- lib_nfse.prg (~22 ocorrências) — geração de itens da NFSe (exemplo prático documentado no consolidado)

### Observações / Inferências assumidas
- Estrutura simples e coerente com um "detalhe de nota de serviço"; menor complexidade tributária que FRSCOMP (não foram encontrados campos de ICMS/ICMS-ST, como esperado para serviços).

---

## FNFS2

**Propósito de negócio:** Cabeçalho de uma **segunda série de Notas Fiscais de Saída**, usado especificamente no fluxo de trocas/devoluções via ORM (Ordem de Retirada de Mercadoria — coleta agendada na casa do cliente). Quando uma ORM é cancelada ou uma devolução é processada por coleta, o sistema gera/consulta uma nota nesta tabela (referenciada por `FTROCAS_ORM->RNFS2` / `RFILNFS2`), separada da FRSAID principal.

**Prefixo de campos:** S (mesmo padrão de FRSAID)

**Chave de consulta / índice principal:** `STR(SEMP,1) + SFIL + STR(SNUMDOC,6) + SSERIE` (índice 1 — mesma estrutura de FRSAID, confirmado por `Fnfs2->(DbSeek(Str(erent->temp,1)+erent->tfil+Str(erent->tdocext,6)+erent->tserie))`, ou seja, buscada pela chave fiscal da nota de devolução ERENT). Também confirmado índice alternativo por `SEMP+SFIL+SNUMDOC(9)+SSERIE+SCLI+STIPDOC` em `cancela_orm.prg`.

### Campos

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| SEMP | NUMBER(1) [INFERÊNCIA, mesmo padrão FRSAID] | Empresa | grep + analogia |
| SFIL | CHAR(2) [INFERÊNCIA] | Filial | grep + analogia |
| SNUMDOC | NUMBER(6/9) [INFERÊNCIA — visto como STR(...,9) em cancela_orm.prg] | Número do documento | grep |
| SSERIE | CHAR(2) [INFERÊNCIA] | Série | grep |
| STIPDOC | CHAR(2) [INFERÊNCIA] | Tipo de documento | grep |
| SDTDOC | DATE [INFERÊNCIA] | Data do documento | grep |
| SCLI | CHAR(7) [INFERÊNCIA] | Cliente | grep |
| SNOMCLI | CHAR [INFERÊNCIA] | Nome do cliente (desnormalizado) | grep |
| SMERC | NUMBER [INFERÊNCIA] | Valor da mercadoria | grep |
| SICM | NUMBER [INFERÊNCIA] | Valor do ICMS | grep |
| SBCICM | NUMBER [INFERÊNCIA] | Base de cálculo do ICMS | grep |
| SCONFINS | NUMBER [INFERÊNCIA] | Valor/alíquota da COFINS | grep |
| SDESPSRV | NUMBER [INFERÊNCIA] | Despesa de serviço | grep |
| SNOP | CHAR(5) [INFERÊNCIA] | Natureza de operação | grep |
| SNFE | CHAR/L [INFERÊNCIA — usado como `fnfs2->snfe` em condição booleana] | Indicador se é NFe (vs. impresso) | ganlib2.prg:44202 |
| SNF_CANC | NUMBER [INFERÊNCIA] | Número da NF cancelada relacionada | grep |
| SSERIE_CAN | CHAR(2) [INFERÊNCIA] | Série de cancelamento | grep |
| SCANC | NUMBER/L [INFERÊNCIA, mesmo padrão FRSAID] | Indicador de cancelamento | grep, cancela_orm.prg |
| SPED | NUMBER(7) [INFERÊNCIA] | Pedido | grep |
| STAB | CHAR(2) [INFERÊNCIA] | Tabela de venda | grep |
| SORM | NUMBER [INFERÊNCIA, por analogia a FTROCAS_ORM.RORM] | Número da ORM vinculada | grep |
| SVOL | NUMBER [INFERÊNCIA] | Quantidade de volumes | grep |
| STRANS | CHAR(7) [INFERÊNCIA] | Transportadora | grep |
| SVEND | CHAR(7) [INFERÊNCIA] | Vendedor | grep |
| SUSER | CHAR(10) [INFERÊNCIA] | Usuário | grep |
| SENDER | CHAR [INFERÊNCIA] | Endereço de entrega/coleta | grep |
| SBAIR | CHAR [INFERÊNCIA] | Bairro | grep |
| SCID | CHAR [INFERÊNCIA] | Cidade | grep |
| SCEP | CHAR(9) [INFERÊNCIA] | CEP | grep |
| SFLAGCTB | CHAR(1) [INFERÊNCIA] | Flag de contabilização | grep |
| SPROCNOVO | LOGICAL [INFERÊNCIA — atribuído como `.t.` no código, "req.FI_023"] | Indicador de processamento pelo "novo fluxo" (projeto Fundação) | ganlib2.prg:46986,47079 |

### Relacionamentos
- `SEMP+SFIL+SNUMDOC+SSERIE` (via `ERENT->TDOCEXT+TSERIE`) → **ERENT** (fora do domínio) — nota de devolução que originou esta NF de saída de coleta
- `SORM` → **FTROCAS_ORM** (`RORM`, fora do domínio) — ordem de coleta vinculada
- Compartilha estrutura conceitual com **FRSAID**, mas é fisicamente uma tabela separada

### Rotinas .prg relevantes
- ganlib2.prg (~139 ocorrências) — regras de geração/atualização de devolução com ORM
- trocas.prg (~62 ocorrências) — fluxo de trocas
- cancela_orm.prg (~16 ocorrências) — cancelamento de ORM e ajuste de FNFS2

### Observações / Inferências assumidas
- O propósito exato de "por que uma segunda tabela de NF de saída, e não reaproveitar FRSAID" não está documentado explicitamente no código revisado; a inferência (nota de saída específica para logística reversa/coleta agendada) é baseada no forte acoplamento com `FTROCAS_ORM` e `ERENT` observado nos call sites. Recomenda-se validação com o time de negócio antes de decidir se, na reescrita, FNFS2 deve ser unificada com FRSAID (adicionando um campo discriminador) ou mantida separada.
- Todos os campos são [INFERÊNCIA] — não há cobertura no arquivo consolidado para esta tabela.

---

## FNFCONTR

**Propósito de negócio:** Tabela de controle/vínculo entre uma Nota Fiscal de Serviço (FNFSERV) e o certificado de serviço vendido (FRSERV), permitindo relação 1 serviço → N notas fiscais (por exemplo, reemissões ou parcelamentos de faturamento de um mesmo serviço).

**Prefixo de campos:** N

**Chave de consulta / índice principal:** Índice 1 = `NEMP + NFIL + NNF + NSERIE`. Índice 2 = `NCHAVESRV` (9 dígitos) — confirmado no consolidado e por `FNFCONTR->(DbSetOrder(2), DbSeek(cChave))`.

### Campos

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| NEMP | NUMBER(1) [INFERÊNCIA] | Empresa (chave) | consolidado (índice) + grep |
| NFIL | CHAR(2) [INFERÊNCIA] | Filial (chave) | consolidado (índice) + grep |
| NNF | NUMBER(6) [INFERÊNCIA] | Número da nota (chave, = FNFSERV.FNF) | consolidado (índice) + grep |
| NSERIE | CHAR(2) [INFERÊNCIA] | Série (chave, = FNFSERV.FSERIE) | consolidado (índice) + grep |
| NCHAVESRV | NUMBER(9) | Chave do certificado de serviço (= FRSERV->GCHAVESERV) | consolidado_analises_legadas.md |
| NCHAVEPAGO | NUMBER(9) [INFERÊNCIA] | Chave de pagamento vinculada | grep |
| NSTATUS | CHAR(1) [INFERÊNCIA] | Status do vínculo | grep |
| NFLAGCTB | CHAR(1) [INFERÊNCIA] | Flag de contabilização | grep |

### Relacionamentos
- `NEMP+NFIL+NNF+NSERIE` → **FNFSERV** (`FEMP+FFIL+FNF+FSERIE`) — nota vinculada
- `NCHAVESRV` → **FRSERV** (`GCHAVESERV`, fora do domínio) — certificado de serviço original (1:N — um serviço pode gerar múltiplas notas ao longo do tempo)

### Rotinas .prg relevantes
- lib_nfse.prg (~32 ocorrências)
- rpsgera_tambore.prg (~22 ocorrências) — geração de RPS
- gan_2.prg (~21 ocorrências)
- ganlib4.prg / ganlib2.prg (~19 cada)

### Observações / Inferências assumidas
- Apenas a chave e `NCHAVESRV` estão confirmados pelo consolidado; os demais 6 campos são inferência de baixa/média confiança baseada em nomenclatura e contexto de uso.

---

## FRSOBS

**Propósito de negócio:** Observações/texto livre associadas a uma Nota Fiscal de Saída (FRSAID) — até 5 linhas de observação por nota, usadas para informações complementares impressas no documento fiscal ou para controle interno.

**Prefixo de campos:** O

**Chave de consulta / índice principal:** `STR(OEMP,1) + OFIL + STR(ONUM,6) + OSERIE` (inferido por analogia direta com a chave de FRSAID, já que as buscas em `frsobs->(DbSeek(...))` usam exatamente `str(frsaid->semp,1)+frsaid->sfil+str(frsaid->snumdoc,6)+frsaid->sserie` como argumento — ex. `ganlib1.prg:402`, `9377`).

### Campos

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| OEMP | NUMBER(1) [INFERÊNCIA] | Empresa (parte da chave, = FRSAID.SEMP) | grep + padrão de busca |
| OFIL | CHAR(2) [INFERÊNCIA] | Filial (parte da chave, = FRSAID.SFIL) | grep + padrão de busca |
| ONUM | NUMBER(6) [INFERÊNCIA] | Número do documento (parte da chave, = FRSAID.SNUMDOC) | grep + padrão de busca |
| OSERIE | CHAR(2) [INFERÊNCIA] | Série (parte da chave, = FRSAID.SSERIE) | grep + padrão de busca |
| OTAB | CHAR(2) [INFERÊNCIA] | Tabela de venda (desnormalizado) | grep |
| OPED | NUMBER(7) [INFERÊNCIA] | Pedido (desnormalizado) | grep |
| OBS1 | VARCHAR2(72) [INFERÊNCIA, por analogia a FTROCAS.ROBS1] | Linha de observação 1 | grep |
| OBS2 | VARCHAR2(72) [INFERÊNCIA] | Linha de observação 2 | grep |
| OBS3 | VARCHAR2(72) [INFERÊNCIA] | Linha de observação 3 | grep |
| OBS4 | VARCHAR2(72) [INFERÊNCIA] | Linha de observação 4 | grep |
| OBS5 | VARCHAR2(72) [INFERÊNCIA] | Linha de observação 5 | grep |

### Relacionamentos
- `OEMP+OFIL+ONUM+OSERIE` → **FRSAID** (`SEMP+SFIL+SNUMDOC+SSERIE`) — observações da nota (N:1, tipicamente 1:1 na prática)

### Rotinas .prg relevantes
- ganlib1.prg (~27 ocorrências) — gravação de observações no momento da venda
- ganlib3.prg (e variantes, ~17 cada) — inclusão de observações no XML da NFe (campo `infCpl`, provável)
- extracao_robo.prg (~13 ocorrências) — extração de dados para relatórios/BI

### Observações / Inferências assumidas
- Toda a tabela é [INFERÊNCIA] — o consolidado apenas cita sua existência ("Observações das notas de saída") sem detalhar campos. A estrutura de 5 linhas de observação (OBS1-OBS5) é inferida por comparação direta com a estrutura já confirmada de `FTROCAS` (ROBS1-ROBS3) no mesmo consolidado, ajustada ao que o grep efetivamente revelou (5 linhas, não 3).

---

## FRS_ANT

**Propósito de negócio:** Tabela de controle de **itens vendidos com entrega futura/pendente de remessa** ("antecipação de venda") — registra a quantidade vendida (`ANQTE`) versus a quantidade já efetivamente remetida ao cliente (`ANQTEREM`) para casos em que a venda é faturada mas a entrega física ocorre em momento posterior (ex.: produto sob encomenda, venda futura).

**Prefixo de campos:** AN

**Chave de consulta / índice principal:** inferida como `STR(ANEMP,1) + ANFIL + STR(ANF,6) + ANSERIE` por analogia direta ao padrão de busca em `caixa_lib.prg` (`seek str(frs_ant->anemp,1)+frs_ant->anfil+str(frs_ant->anf,6)+cSerieAux`, usado como argumento de seek em **outra** tabela, mas construído a partir dos campos de FRS_ANT, confirmando a composição da própria chave de origem).

### Campos

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| ANEMP | NUMBER(1) [INFERÊNCIA] | Empresa | caixa_lib.prg |
| ANFIL | CHAR(2) [INFERÊNCIA] | Filial | caixa_lib.prg |
| ANF | NUMBER(6) [INFERÊNCIA] | Número da NF de venda original | caixa_lib.prg (`getserie(frs_ant->anfil,frs_ant->anf)`) |
| ANSERIE | CHAR(2) [INFERÊNCIA] | Série da NF de venda original | caixa_lib.prg |
| ANCLI | CHAR(7) [INFERÊNCIA] | Cliente | grep |
| ANCOD | CHAR(14) [INFERÊNCIA] | Código do produto pendente | gan_1.prg (`frs_ant->ancod`) |
| ANCODPREV | CHAR(14) [INFERÊNCIA] | Código do produto previsto (pode divergir do entregue) | campanha_apur.prg |
| ANPED | NUMBER(7) [INFERÊNCIA] | Pedido de origem | grep |
| ANTAB | CHAR(2) [INFERÊNCIA] | Tabela de venda | grep |
| ANQTE | NUMBER(5/9,2) [INFERÊNCIA] | Quantidade vendida | caixa_lib.prg (`frs_ant->anqte`) |
| ANQTEREM | NUMBER(5/9,2) [INFERÊNCIA] | Quantidade já remetida | caixa_lib.prg (`frs_ant->anqte-frs_ant->anqterem`) |
| ANUNIT | NUMBER(12,2) [INFERÊNCIA] | Valor unitário | gan_1.prg (`frs_ant->anunit`) |
| SR_RECNO | NUMBER(15) [INFERÊNCIA, padrão observado em outras tabelas] | RecNo Oracle | grep |

### Relacionamentos
- `ANEMP+ANFIL+ANF+ANSERIE` → **FRSAID** (`SEMP+SFIL+SNUMDOC+SSERIE`) — nota de venda original que gerou a pendência
- `ANCOD` → produto (fora do domínio)
- Origina registros em **FRS_REM** quando a remessa é efetivamente realizada (ver relacionamento em FRS_REM)

### Rotinas .prg relevantes
- gan_abce.prg (~56 ocorrências) — maior consumidor, provavelmente tela/rotina de "venda futura"/backorder
- gan_5d.prg (~21 ocorrências)
- ganlib1.prg (~20 ocorrências)
- caixa_lib.prg / caixa_lib_old.prg (~11 cada) — cálculo de saldo pendente de remessa (`xvv1`, `xvv2` acumulando `anunit*(anqte-anqterem)`)
- campanha_apur.prg — apuração de campanha usando código previsto (`ancodprev`)

### Observações / Inferências assumidas
- Toda a tabela é [INFERÊNCIA] de confiança moderada — não consta no arquivo consolidado. A chave composta é inferida pelo padrão de uso consistente em `caixa_lib.prg`, mas não foi encontrado um `DbSetOrder`/`DbSeek` direto sobre a própria FRS_ANT que confirme o índice físico exato (todas as ocorrências usam os campos de FRS_ANT para montar chave de busca em **outras** tabelas, nunca o inverso).

---

## FRS_REM

**Propósito de negócio:** Registro das **remessas efetivamente realizadas** contra pendências de venda futura (contrapartida de FRS_ANT) — um log de entregas parciais/totais de itens vendidos com entrega futura, vinculando a NF de venda original à NF de remessa.

**Prefixo de campos:** RM

**Chave de consulta / índice principal:** `STR(RMEMP,1) + RMFIL + STR(RMNF,6) + RMSERIE` — confirmado por `frs_rem->(dbseek(str((cAlias)->cemp,1)+(cAlias)->cfil+str(nNumeroNF,6)+cSerieAux))` em `ganlib4.prg:28164` e pelo padrão de gravação em `gan_1.prg:43537-43539`.

### Campos

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| RMEMP | NUMBER(1) [INFERÊNCIA] | Empresa | gan_1.prg (`repl rmemp with nfir`) |
| RMFIL | CHAR(2) [INFERÊNCIA] | Filial | gan_1.prg (`rmfil with ffir`) |
| RMNF | NUMBER(6) [INFERÊNCIA] | Número da NF de remessa (nova) | gan_1.prg (`rmnf with n1`) |
| RMSERIE | CHAR(2) [INFERÊNCIA] | Série da NF de remessa | gan_1.prg (`rmserie with frs_ant->anserie`) |
| RMNFDT | DATE [INFERÊNCIA] | Data da NF de remessa | gan_1.prg (`rmnfdt with frsaid->sdtdoc`) |
| RMNFORI | NUMBER(6) [INFERÊNCIA] | Número da NF de venda original | gan_1.prg (`rmnfori with frs_ant->anf`) |
| RMCOD | CHAR(14) [INFERÊNCIA] | Código do produto remetido | gan_1.prg (`rmcod with hRegtp:rscod` ou `frscomp->rscod`) |
| RMCODORI | CHAR(14) [INFERÊNCIA] | Código do produto na venda original | gan_1.prg (`rmcodori with frs_ant->ancod`) |
| RMQTE | NUMBER(5/9,2) [INFERÊNCIA] | Quantidade remetida | gan_1.prg (`rmqte with hRegtp:rsqte` ou `frscomp->rsqte`) |
| RMUNIT | NUMBER(12,2) [INFERÊNCIA] | Valor unitário | gan_1.prg (`rmunit with frs_ant->anunit`) |
| RMCLI | CHAR(7) [INFERÊNCIA] | Cliente | gan_1.prg (`rmcli with frsaid->scli`) |
| RMUSER (visto como campo no `repl`) | CHAR(10) [INFERÊNCIA] | Usuário | gan_1.prg (`rmuser with frsaid->suser`) — **nota:** não apareceu na lista de grep de campos únicos de `frs_rem->`, mas aparece no `repl ... rmuser with ...`; possível que a atribuição use outro alias/contexto. Marcar para validação. |

### Relacionamentos
- `RMEMP+RMFIL+RMNF+RMSERIE` → **FRSAID** (`SEMP+SFIL+SNUMDOC+SSERIE`) — a NF de remessa em si é uma FRSAID
- `RMEMP+RMFIL+RMNFORI+RMSERIE(original)` → **FRS_ANT** — pendência que está sendo baixada/atendida
- `RMCODORI` → **FRS_ANT** (`ANCOD`) — produto pendente original

### Rotinas .prg relevantes
- gan_23f.prg (~31 ocorrências) — maior consumidor
- gan_1.prg (~18 ocorrências) — gravação de remessa (`UpdLC`, `repl rmemp with...`)
- rel_conciliactb.prg (~17 ocorrências) — conciliação contábil usando dados de remessa
- trocas.prg (~14 ocorrências)
- loja.prg (~10 ocorrências)

### Observações / Inferências assumidas
- Toda a tabela é [INFERÊNCIA]. O campo `RMUSER` é citado em código (`repl ... rmuser with frsaid->suser`) mas não apareceu isoladamente na lista de campos únicos extraída via grep de `frs_rem->CAMPO` — possivelmente por ter sido usado apenas do lado esquerdo de um `repl` dentro de um bloco `sele frs_rem` implícito, sem prefixo de alias explícito nessa linha específica. Recomenda-se validação direta contra o Oracle.

---

## CABENT

**Propósito de negócio:** "Cabeçalho de Entrada" — tabela de controle de **recebimento/agendamento de mercadorias** vindas de fornecedores (compras), incluindo dados de EDI (Eletronic Data Interchange), CFOP, frete, datas de despacho/previsão/vencimento e status de conferência. Incluída no domínio de saída porque é fortemente referenciada em conjunto com `FRSAID` em rotinas de regime especial/apuração fiscal (`libregime.prg`) e porque alimenta o agendamento de recebimento que impacta a emissão fiscal cruzada (nota de saída do fornecedor / nota de entrada da loja). **Observação importante:** por seu conteúdo (fornecedor, CNPJ, CFOP, entrada de mercadoria), CABENT é conceitualmente mais próxima do domínio de **entrada/compras** — está documentada aqui por ter sido explicitamente listada no escopo solicitado, mas seu relacionamento primário é com o processo de EDI de fornecedores, não com a emissão de NFe de venda.

**Prefixo de campos:** sem prefixo fixo (nomes descritivos).

**Chave de consulta / índice principal:**
- Índice 1 (inferido): `PEDIDO(9) + DTAPREV` — baseado em `cabent->(dbsetorder(1), DbSeek(StrZero(n3,9)+dtos(DT1)))` (`ganlib1.prg:1220,75623`).
- Índice 2 (confirmado): `CNPJ + NF + DTOS(DTEMISSAO) + STR(SEQNF,2)` — confirmado por `Cabent->(dbsetorder(2), dbseek(cCnpj+cNFiscal+dtos(ddtemissao)+str(nseqnf,2)))` (`gan_supply.prg:13253`) e por `OrdSetRelation` idêntico em `gan_467.prg:47533`.
- Índice 6 (inferido): `CHNFE` (chave de acesso NFe) — `cabent->(dbsetorder(6), DbSeek(cChaveNFE))` (`libregime.prg:4469`).

### Campos

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| CNPJ | VARCHAR2(14/18) [INFERÊNCIA, campo é alfanumérico — "DMND0002149 CNPJ ALFANUMERICO" indica futura mudança de formato] | CNPJ do fornecedor (parte da chave 2) | edinfimp.prg, gan_supply.prg |
| CODFOR | CHAR(7) [INFERÊNCIA] | Código do fornecedor | grep |
| FORNECEDOR (não confirmado neste alias — ver ARQ_CP) | — | — | — |
| NF | CHAR/NUMBER(6) [INFERÊNCIA — usado como `val(cabent->NF)`] | Número da nota fiscal (parte da chave 2) | edinfimp.prg |
| NF_IMP | CHAR [INFERÊNCIA] | Indicador/número de NF de importação | grep |
| SERIE | CHAR(2) [INFERÊNCIA — usado como `StrTran(cabent->serie,"S","")`] | Série da nota fiscal | edinfimp.prg |
| CHNFE | VARCHAR2(44) [INFERÊNCIA] | Chave de acesso da NFe do fornecedor | edinfimp.prg (`cabent->CHNFE := cCHNFE`) |
| CHAVEENTRA | VARCHAR2 [INFERÊNCIA] | Chave de entrada (controle interno de recebimento) | grep |
| CFOP | CHAR(4/5) [INFERÊNCIA] | CFOP da operação | edinfimp.prg (`detent->cfop := cabent->cfop`) |
| DTEMISSAO | DATE | Data de emissão da NF (parte da chave 2) | consolidado padrão + gan_supply.prg |
| DATAENTRAD | DATE [INFERÊNCIA] | Data de entrada física da mercadoria | grep |
| DATA_REF | DATE [INFERÊNCIA] | Data de referência | grep |
| DTAPREV | DATE [INFERÊNCIA, parte do índice 1] | Data prevista de agendamento | ganlib1.prg |
| DTPREVISAO | DATE [INFERÊNCIA] | Data de previsão (variante de DTAPREV) | grep |
| DTDESPACHO | DATE [INFERÊNCIA] | Data de despacho pelo fornecedor | grep |
| DTVENCTO | DATE [INFERÊNCIA] | Data de vencimento (financeiro) | grep |
| DTCANC | DATE [INFERÊNCIA] | Data de cancelamento | grep |
| HORA_REF | CHAR/DATETIME [INFERÊNCIA] | Hora de referência | grep |
| FILIAL | CHAR(2) [INFERÊNCIA] | Filial (usado como `myat(cabent->FILIAL, cFilEstReg()...)`) | edinfimp.prg |
| FRETE | NUMBER [INFERÊNCIA] | Valor do frete | grep |
| PEDIDO | NUMBER(9) [INFERÊNCIA, parte do índice 1] | Número do pedido de compra | ganlib1.prg |
| PED_ORIGEM | NUMBER [INFERÊNCIA — comparado com PEDIDO: `Alltrim(cabent->pedido) <> Alltrim(cabent->ped_origem)`] | Pedido de origem (antes de renegociação/split) | libregime.prg:4480 |
| SEQNF | NUMBER(2) [INFERÊNCIA, parte do índice 2] | Sequência da nota fiscal (para casos de múltiplas entradas com mesma chave) | gan_supply.prg |
| STATUS | CHAR(1) [INFERÊNCIA] | Status do registro (ex. "A"=Agendado — `CABENT->STATUS = "A"` citado em comentário) | drp_agendamento.prg:1241 |
| SUMARIZADO | CHAR/L [INFERÊNCIA] | Indicador de sumarização/consolidação | grep |
| ARQ | VARCHAR2 [INFERÊNCIA] | Nome do arquivo de origem (EDI) | grep |
| USRCANC | CHAR(10) [INFERÊNCIA] | Usuário que cancelou | grep |
| USRPREV | CHAR(10) [INFERÊNCIA] | Usuário que previu/agendou | grep |

### Relacionamentos
- `CNPJ+NF+DTEMISSAO+SEQNF` → **DETENTLIB** (fora do domínio, `DETENTLIB->CNPJ+NF+DTEMISSAO+SEQNF`) — detalhe de itens da entrada (`gan_supply.prg:12236`)
- `PEDIDO` → pedido de compra (fora do domínio)
- `CFOP` → `detent->cfop` (fora do domínio) — propagação de CFOP para o detalhe
- `CHNFE` → potencialmente cruzada com **FR_NFE**/**ERENT** para validação de chave de NFe recebida via EDI

### Rotinas .prg relevantes
- ganlib2.prg (~183 ocorrências) — maior consumidor, regras de EDI/entrada
- gan_467.prg / gan_467_old.prg (~70 cada)
- libregime.prg (~57 ocorrências) — apuração de regime especial (cruza com FRSAID)
- edinfimp.prg (~47 ocorrências) — importação de EDI de fornecedor (nota fiscal de entrada eletrônica)
- relst.prg (~37 ocorrências)
- drp_agendamento.prg — tela de agendamento de recebimento (usa `SELECT pedido FROM cabent`, SQL embutido)
- gan_supply.prg — módulo de supply chain

### Observações / Inferências assumidas
- Esta é a tabela com maior incerteza quanto ao pertencimento ao domínio "fiscal de saída" propriamente dito — foi documentada por estar explicitamente listada no escopo, mas os achados de código apontam fortemente para um papel em **entrada/recebimento de compras** (EDI de fornecedor), com uso em apuração fiscal cruzada. Recomenda-se ao time de negócio confirmar se CABENT deveria estar antes no domínio "fiscal de entrada".
- Todos os campos são [INFERÊNCIA].

---

## AFRSAID

**Propósito de negócio:** **Não é uma tabela distinta** — é um **segundo work area (alias)** aberto sobre a mesma tabela física **FRSAID**, usado quando a rotina precisa manter dois cursores simultâneos e independentes sobre FRSAID (por exemplo, iterando um registro principal enquanto consulta/compara outro registro da mesma tabela, como em conferência de notas ou verificação de duplicidade). Padrão comum em Clipper/xHarbour (`DbUseArea(..., "FRSAID", "AFRSAID", ...)`).

**Prefixo de campos:** S (idêntico a FRSAID, pois é a mesma tabela física).

**Chave de consulta / índice principal:** mesma de FRSAID — `SEMP+SFIL+SNUMDOC+SSERIE` (índice 1), confirmado por `afrsaid->(DbSetOrder(1))` seguido de `afrsaid->(DbSeek(str(nfir,1)+ffir+str(nNotaEnvio,6)))` em `gan_1.prg:24594-24595`.

### Campos
Subconjunto de campos de FRSAID efetivamente referenciados através do alias `AFRSAID` no código (17 campos, todos já documentados na seção FRSAID acima): `SCANC, SCLI, SDESPSRV, SDTDOC, SEMP, SENC_CP, SFIL, SFIL_EST, SHRDOC, SMERC, SNFENTR, SNUMDOC, SPED, SSERIE, STAB, STIPDOC, SVEND`.

### Relacionamentos
- É a própria **FRSAID** (mesma tabela física, alias diferente) — sem relacionamento adicional a documentar.

### Rotinas .prg relevantes
- ss_gan_menu_pendcx.prg (~56 ocorrências) — maior consumidor, tela de pendências de caixa
- ss_gan_menu_perfil.prg (~31 ocorrências)
- gan_467.prg / gan_467_old.prg (~31 cada)
- move_aa.prg (~26 ocorrências)
- import_ficha.prg (~18 ocorrências)
- extservaud.prg — auditoria de serviços, usa `DevProd("afrsaid", lcAlias)`

### Observações / Inferências assumidas
- Confirmado com alta confiança que é a mesma tabela física de FRSAID, e não uma tabela Oracle separada — nenhum `DbCreate` ou definição de estrutura própria foi encontrado para "afrsaid", e o padrão de nomenclatura (prefixo `A` + nome da tabela original) é usado de forma consistente em outras partes do sistema legado para indicar "alias auxiliar".
- **Na reescrita, AFRSAID não deve gerar uma tabela separada** — deve ser tratado apenas como um segundo cursor/consulta sobre FRSAID.

---

## FNF_REF

**Propósito de negócio:** Tabela **crítica** de relacionamento entre notas fiscais — é o único mecanismo confiável para vincular uma nota de devolução (ERENT, entrada) com a nota de venda original que a originou (FRSAID, saída), ou vice-versa. Também suporta o vínculo entre outros pares de documentos referenciados (complementos, ajustes).

**Prefixo de campos:** sem prefixo fixo.

**Chave de consulta / índice principal:**
- Índice 1: `ENT_SAI + KEYDOC_ORI` (confirmado: `FNF_REF->(DbSetOrder(1),dbSeek(FR_NFE->ENT_SAI+FR_NFE->KEYDOC_ORI))`, `ganlib3.prg:7475`)
- Índice 2: `ENT_SAIREF + KEYDOC_REF` (confirmado por comentário explícito no código: `FNF_REF->(DbSetOrder(2)) //02-ENT_SAIREF+KEYDOC_REF`, `ganlib3.prg:21652`)

### Campos

| Campo Oracle | Tipo | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ENT_SAI | CHAR(1) | | Tipo do documento de **origem** (sendo emitido): 'E'=Entrada (devolução/ERENT), 'S'=Saída (venda/FRSAID) | consolidado_analises_legadas.md |
| KEYDOC_ORI | CHAR(15) | | Chave composta do documento de **origem**. Para ERENT: `STR(TEMP,1,0)+TFIL+STR(TDOCINT,9,0)`. Para FRSAID (quando ENT_SAI='S'): `STR(SEMP,1,0)+SFIL+STR(SNUMDOC,6,0)+SSERIE` | consolidado_analises_legadas.md |
| ENT_SAIREF | CHAR(1) | | Tipo do documento **referenciado**: 'S'=Saída (venda original/FRSAID), 'E'=Entrada (ERENT) | consolidado_analises_legadas.md |
| KEYDOC_REF | CHAR(15) | | Chave composta do documento **referenciado**. Para FRSAID: `STR(SEMP,1,0)+SFIL+STR(SNUMDOC,6,0)+SSERIE` | consolidado_analises_legadas.md |
| CH_NFREF | CHAR(44) | | Chave de acesso NFe do documento **referenciado** (a nota que está sendo devolvida/referenciada) | consolidado_analises_legadas.md |

**Nota sobre espaços:** as chaves compostas (`KEYDOC_ORI`, `KEYDOC_REF`) têm tamanho fixo (15 caracteres) e podem conter espaços entre os componentes (ex.: `"12F    10420  "` = Empresa 1 + Filial "2F" + espaços + Doc 10420 + espaços). Usar `TRIM()`/`RTRIM()` em comparações Oracle.

### Relacionamentos
- `ENT_SAI + KEYDOC_ORI` → **ERENT** (quando ENT_SAI='E') ou **FRSAID** (quando ENT_SAI='S')
- `ENT_SAIREF + KEYDOC_REF` → **FRSAID** (quando ENT_SAIREF='S') ou **ERENT** (quando ENT_SAIREF='E')
- `CH_NFREF` → **FRSAID.SCHAVE_NFE** (join direto, mais rápido por ser campo indexado, recomendado no código-fonte de referência)
- `KEYDOC_ORI` → **FR_NFE.KEYDOC_ORI** (mesma composição de chave, tabela de controle de eventos)

### Exemplo real de preenchimento (validado em produção)
```
ENT_SAI........ [E]    -- devolução sendo emitida (ERENT)
KEYDOC_ORI..... [12F    10420  ]  -- Empresa 1, Filial 2F, Doc 10420 (ERENT.TDOCINT)
ENT_SAIREF..... [S]    -- referencia uma nota de saída (venda original)
KEYDOC_REF..... [12F 13019U1   ]  -- Empresa 1, Filial 2F, NF 13019, Série U1 (FRSAID)
CH_NFREF....... [32260443708379014909550010000130191100130190]  -- chave NFe da venda
```

### Rotinas .prg relevantes
- ganlib3.prg (e variantes ganlib3_old.prg/ganlib3_new.prg/ganlib3_old_090926.prg, ~44 ocorrências cada) — geração da NFe de devolução, grava o vínculo em FNF_REF
- corretor_nfe.prg (~17 ocorrências) — correção manual de vínculos
- rel_paraiba.prg (~16 ocorrências) — relatório fiscal específico (regime PB, consistente com os campos PBVF_*/REPB_* vistos em FRSCOMP)

### Observações / Inferências assumidas
- Esta é a tabela de relacionamento **mais bem documentada** de todo o domínio no arquivo consolidado (seção dedicada e validada em produção). Todos os 5 campos e ambos os índices foram confirmados tanto pelo consolidado quanto por grep direto no código — confiança alta.
- Regra de ouro citada no consolidado: **não usar** `TTIPDOC IN ('DV','DE')` como filtro adicional no join com ERENT — aceitar todos os tipos de documento, pois o vínculo correto é garantido apenas pela chave FNF_REF.

---

## ARQSAP [TABELA TEMPORÁRIA / ALIAS REUTILIZADO]

**Propósito de negócio:** **`ARQSAP` não é o nome de uma tabela Oracle fixa** — é um **nome de alias genérico e reutilizado** por múltiplas rotinas independentes para trocar/conferir dados com o SAP, cada uma criando seu próprio arquivo temporário (DBF local) sob este alias, com estruturas de campos **diferentes** entre si. Confirmado por `use &pArquivo in workarea() alias arqsap` (nome de arquivo vindo de variável) em `ganlib2.prg:19585`, `monitor_sap_v2.prg:1433`, e `use &cArqTemp new EXCLUSIVE alias ARQSAP` em `ver_media.prg:81`.

Usos identificados no código:
1. **Exportação de cadastro de clientes para SAP** (`ganlib2.prg`, `monitor_sap_v2.prg`) — campos tipo `CHAVE, PRONTO, EMPRESA, ORGVEN, NOME, ENDERECO, CNPJ, CPF, ...` (fora do domínio fiscal de saída, não documentado aqui em detalhe).
2. **Conferência de Média Móvel / valores GAN x SAP** (`ver_media.prg`) — este é o uso relevante ao domínio fiscal de saída, documentado abaixo.

### Campos (contexto: conferência fiscal GAN x SAP, ver_media.prg)

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| CHAVESAP | CHAR(15) [INFERÊNCIA — `substr(cLinha,06,15)`] | Chave de identificação do lançamento no arquivo SAP importado | ver_media.prg:190 |
| CHAVEFRETE | CHAR [INFERÊNCIA] | Chave de frete (usado em contexto de conferência de frete/fiscal, arquivos correlatos) | grep (csc_fiscal_sxef.prg, ext_ent_sai.prg) |
| VRSAP | NUMBER [INFERÊNCIA — `val(strtran(strtran(substr(cLinha,25,17),".",""),",","."))`] | Valor conforme registrado no SAP | ver_media.prg:191 |
| VRGAN | NUMBER [INFERÊNCIA] | Valor conforme calculado/registrado no GAN (origem: FRSAID) | ver_media.prg:292 |
| DIFERENCA | NUMBER [INFERÊNCIA — `vrsap - vrgan`] | Diferença entre valor SAP e valor GAN | ver_media.prg:293 |
| DTDOC | DATE [INFERÊNCIA — `Hfrsaid:sdtdoc`] | Data do documento (origem: FRSAID.SDTDOC) | ver_media.prg:291 |
| TIPMOV | CHAR(2) [INFERÊNCIA — `Hfrsaid:stipdoc`] | Tipo de movimento (origem: FRSAID.STIPDOC) | ver_media.prg:294 |
| MENSAGEM | VARCHAR2 [INFERÊNCIA] | Mensagem de resultado da conferência (ex. "Nota nao encontrada no SAP") | ver_media.prg:304 |
| NF_COMPRA | NUMBER [INFERÊNCIA] | Número da NF de compra relacionada (contexto de frete/compra) | grep |
| SR_COMPRA | NUMBER [INFERÊNCIA] | Referência de compra | grep |
| FORNECEDOR | CHAR(7) [INFERÊNCIA] | Fornecedor (contexto de frete/compra) | grep |
| FRETE | NUMBER [INFERÊNCIA] | Valor de frete | grep |
| FT_ICM | NUMBER [INFERÊNCIA] | Valor de ICMS sobre frete | grep |
| FT_PIS | NUMBER [INFERÊNCIA] | Valor de PIS sobre frete | grep |
| FT_COFINS | NUMBER [INFERÊNCIA] | Valor de COFINS sobre frete | grep |
| FT_LIQ | NUMBER [INFERÊNCIA] | Valor líquido de frete | grep |

### Relacionamentos
- Compara valores de **FRSAID** (`SDTDOC`, `STIPDOC`) com um arquivo-texto exportado do SAP — não há relacionamento Oracle-a-Oracle, é uma ponte de arquivo.

### Rotinas .prg relevantes
- ver_media.prg — "Programa para conferência da MEDIA MOVEL" (conferência de custo médio GAN x SAP)
- monitor_sap_v2.prg — exportação de cadastro de clientes (uso não-fiscal do mesmo alias)
- ganlib2.prg — idem
- csc_fiscal_sxef.prg, ext_ent_sai.prg, ext_ent_sai_2.prg, extr_nf_es_filiais.prg, gera_arq_dia_safx.prg, rel_entradas.prg, rel_valida_vendas.prg — outros consumidores dos campos de frete/fiscal (FT_ICM, FT_PIS, FT_COFINS, NF_COMPRA) sob o mesmo alias reutilizável

### Observações / Inferências assumidas
- **Achado importante:** ao tentar documentar "a tabela ARQSAP", ficou claro que não existe uma única tabela com esse nome — é um padrão de nomenclatura de alias reaproveitado para arquivos de troca com SAP em pelo menos 2 contextos de negócio distintos (cadastro de clientes e conferência fiscal/custo). **Nenhuma das variantes é uma tabela Oracle persistente** — ambas são DBFs temporários criados em tempo de execução (`CriaArqTMP2()`, `use &pArquivo`).
- Na reescrita, isso deve virar um mecanismo de importação/reconciliação (ex. staging table ou processo ETL), não uma tabela de domínio fiscal.

---

## ARQ_CP — **NÃO É UMA TABELA** (variável/alias dinâmico)

**Achado crítico:** `arq_cp` **não é um nome de tabela nem um alias fixo** no código-fonte. É uma **variável local** que armazena dinamicamente o nome de uma de duas tabelas reais, dependendo de condição de negócio:

```
gan_467.prg:12172:  arq_cp = if(at(ffir,_filrj)>0 .and. cx=="VN", "fcarp_cp", "fcped_cp")
```

Ou seja: se a filial (`ffir`) está na lista de filiais "_filrj" e o contexto é venda (`cx=="VN"`), `arq_cp` recebe a string `"fcarp_cp"`; caso contrário, recebe `"fcped_cp"`. Todas as ocorrências subsequentes de `arq_cp->CAMPO` no código são, na verdade, escritas como `&arq_cp->CAMPO` (macro-substituição — `&` expande a variável para o nome literal do alias antes da execução). **Confirmado por grep: não existe nenhuma ocorrência literal de `arq_cp->CAMPO` sem o operador de macro `&` no código-fonte.**

Isso significa que os 15 campos capturados pelo grep automatizado (`DAL_ICM, DAT_DESC, DBOX, DCOD, DEMP, DENC_CP, DFIL, DPED, DQTE, DREDCOFINS, DREDPIS, DRUA, DTAB, DTX_DESC, DUNIT`) pertencem, na verdade, às tabelas **FCARP_CP** e/ou **FCPED_CP** (prefixo `D`) — tabelas de **composição de pedido/carrinho de vendas**, que estão **fora do domínio de notas fiscais de saída** propriamente dito (são tabelas de pedido, não de nota fiscal emitida).

### Campos (pertencentes a FCARP_CP / FCPED_CP, referenciados via `&arq_cp->`)

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| DEMP | NUMBER(1) [INFERÊNCIA] | Empresa | gan_467.prg |
| DFIL | CHAR(2) [INFERÊNCIA] | Filial | gan_467.prg |
| DPED | NUMBER(7) [INFERÊNCIA] | Pedido | gan_467.prg |
| DTAB | CHAR(2) [INFERÊNCIA] | Tabela de venda | gan_467.prg |
| DCOD | CHAR(14) [INFERÊNCIA] | Código do produto | gan_467.prg |
| DQTE | NUMBER(5,2) [INFERÊNCIA] | Quantidade | gan_467.prg |
| DUNIT | NUMBER(12,2) [INFERÊNCIA] | Valor unitário | gan_467.prg |
| DAL_ICM | NUMBER(5,2) [INFERÊNCIA] | Alíquota de ICMS | gan_467.prg |
| DBOX | CHAR [INFERÊNCIA] | Box de separação | gan_467.prg |
| DRUA | CHAR [INFERÊNCIA] | Rua/localização de separação | gan_467.prg |
| DENC_CP | NUMBER [INFERÊNCIA] | Encargo (contas a pagar) | gan_467.prg |
| DREDCOFINS | NUMBER(5,2) [INFERÊNCIA] | % Redução de COFINS | gan_467.prg |
| DREDPIS | NUMBER(5,2) [INFERÊNCIA] | % Redução de PIS | gan_467.prg |
| DAT_DESC | DATE [INFERÊNCIA] | Data de desconto | gan_467.prg |
| DTX_DESC | NUMBER(5,2) [INFERÊNCIA] | Taxa/percentual de desconto | gan_467.prg |

### Relacionamentos
- Via `arq_ped` (outra variável dinâmica, mesmo padrão: `cemp/cfil/cped/ctab`) — composição de pedido de venda, fora do domínio fiscal de saída propriamente dito.
- Indiretamente relacionado a **FRSCOMP**: no código, os valores de `&arq_cp` (quantidade, código, valor unitário) são comparados com `RSCOD`, `RSUNIT`, `RSQTE` de FRSCOMP durante a conferência de composição de venda (`gan_467.prg:12432`).

### Rotinas .prg relevantes
- gan_467.prg / gan_467_old.prg — única fonte de uso identificada (função de conferência/expedição de pedido, linhas ~12172-12699)

### Observações / Inferências assumidas
- **Recomendação:** remover "ARQ_CP" do escopo deste domínio na modelagem final, ou documentá-la apenas como nota explicativa (como feito aqui) — as tabelas reais por trás dela (FCARP_CP, FCPED_CP) pertencem ao domínio de **pedidos/carrinho de compras**, não ao de notas fiscais de saída, e merecem documentação própria nesse outro domínio.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    FRSAID ||--o{ FRSCOMP : "SEMP+SFIL+SNUMDOC+SSERIE = RSEMP+RSFIL+RSDOC+RSSERIE"
    FRSAID ||--o| FRSOBS : "SEMP+SFIL+SNUMDOC+SSERIE = OEMP+OFIL+ONUM+OSERIE"
    FRSAID ||--o| FR_NFE : "SEMP+SFIL+SNUMDOC+SSERIE = KEYDOC_ORI (ENT_SAI='S')"
    FRSAID ||--o{ FNF_REF : "SCHAVE_NFE = CH_NFREF (ENT_SAIREF='S')"
    FRSAID ||--o| AFRSAID : "mesma tabela fisica (alias auxiliar)"
    FRSAID ||--o{ FRS_ANT : "SEMP+SFIL+SNUMDOC+SSERIE = ANEMP+ANFIL+ANF+ANSERIE"
    FRS_ANT ||--o{ FRS_REM : "ANEMP+ANFIL+ANF+ANSERIE = RMEMP+RMFIL+RMNFORI+RMSERIE(orig)"
    FRS_REM }o--|| FRSAID : "RMEMP+RMFIL+RMNF+RMSERIE = SEMP+SFIL+SNUMDOC+SSERIE (nota de remessa)"
    FRSAID ||--o| FNFS2 : "referenciada por ERENT->TDOCEXT+TSERIE (fluxo de troca/ORM)"

    FNFSERV ||--o{ FNFSCOMP : "FEMP+FFIL+FNF+FSERIE = NEMP+NFIL+NNF+NSERIE"
    FNFSERV ||--o{ FNFCONTR : "FEMP+FFIL+FNF+FSERIE = NEMP+NFIL+NNF+NSERIE"
    FNFSERV }o--o| FRSAID : "copia dados quando servico tem produto vinculado (cenario DF)"

    FNF_REF }o--|| FRSAID : "ENT_SAIREF='S' + KEYDOC_REF = SEMP+SFIL+SNUMDOC+SSERIE"
    FNF_REF }o--|| ERENT : "ENT_SAI='E' + KEYDOC_ORI = TEMP+TFIL+TDOCINT (fora do dominio)"
    FR_NFE ||--o| FR_NFE_TMP : "espelho local (nao persistente)"
    FR_NFE }o--|| FRSAID : "ENT_SAI+KEYDOC_ORI"

    FNFS2 }o--|| ERENT : "SEMP+SFIL+SNUMDOC+SSERIE = TEMP+TFIL+TDOCEXT+TSERIE (fora do dominio)"

    ARQSAP }o..|| FRSAID : "conferencia externa GAN x SAP (arquivo temporario, nao FK real)"
    CABENT }o..|| FRSAID : "cruzamento em apuracao de regime especial (libregime.prg)"

    FRSAID {
        NUMBER SEMP PK
        CHAR SFIL PK
        CHAR STIPDOC PK
        NUMBER SNUMDOC PK
        CHAR SSERIE PK
        DATE SDTDOC
        CHAR SCLI FK
        NUMBER SMERC
        NUMBER SICM
        NUMBER SIPI
        VARCHAR2 SCHAVE_NFE
        VARCHAR2 CSTAT
        NUMBER SPED
        CHAR STAB
        NUMBER SCANC
    }
    FRSCOMP {
        NUMBER RSEMP PK
        CHAR RSFIL PK
        NUMBER RSDOC PK
        CHAR RSSERIE PK
        CHAR RSCOD PK
        NUMBER RSQTE
        NUMBER RSUNIT
        NUMBER RSPED
        NUMBER RALIQICM
        NUMBER RALIQIPI
        NUMBER RCUST
    }
    FR_NFE {
        VARCHAR2 CHAVE_NF
        VARCHAR2 KEYDOC_ORI
        CHAR ENT_SAI
        VARCHAR2 CSTAT
        VARCHAR2 PROTOCOLO
    }
    FR_NFE_TMP {
        VARCHAR2 CHAVE_NF
        VARCHAR2 KEYDOC_ORI
        CHAR ENT_SAI
    }
    FNFSERV {
        NUMBER FEMP PK
        CHAR FFIL PK
        NUMBER FNF PK
        CHAR FSERIE PK
        CHAR FCLI FK
        NUMBER FVR
        NUMBER FNFE
        CHAR FSTATUS
        CHAR FTIPO_DOC
    }
    FNFSCOMP {
        NUMBER NEMP PK
        CHAR NFIL PK
        NUMBER NNF PK
        CHAR NSERIE PK
        NUMBER NITEM PK
        CHAR NDESC
        NUMBER NVRUNIT
        NUMBER NVRTOT
    }
    FNFCONTR {
        NUMBER NEMP PK
        CHAR NFIL PK
        NUMBER NNF PK
        CHAR NSERIE PK
        NUMBER NCHAVESRV FK
    }
    FNFS2 {
        NUMBER SEMP PK
        CHAR SFIL PK
        NUMBER SNUMDOC PK
        CHAR SSERIE PK
        CHAR SCLI FK
        NUMBER SMERC
        NUMBER SORM FK
    }
    FRSOBS {
        NUMBER OEMP PK
        CHAR OFIL PK
        NUMBER ONUM PK
        CHAR OSERIE PK
        VARCHAR2 OBS1
        VARCHAR2 OBS2
    }
    FRS_ANT {
        NUMBER ANEMP PK
        CHAR ANFIL PK
        NUMBER ANF PK
        CHAR ANSERIE PK
        CHAR ANCOD
        NUMBER ANQTE
        NUMBER ANQTEREM
    }
    FRS_REM {
        NUMBER RMEMP PK
        CHAR RMFIL PK
        NUMBER RMNF PK
        CHAR RMSERIE PK
        NUMBER RMNFORI FK
        CHAR RMCODORI FK
    }
    FNF_REF {
        CHAR ENT_SAI
        CHAR KEYDOC_ORI
        CHAR ENT_SAIREF
        CHAR KEYDOC_REF
        CHAR CH_NFREF
    }
    CABENT {
        VARCHAR2 CNPJ
        CHAR NF
        DATE DTEMISSAO
        NUMBER SEQNF
        CHAR CFOP
        CHAR STATUS
    }
    AFRSAID {
        NUMBER SEMP PK
        CHAR SFIL PK
        NUMBER SNUMDOC PK
        CHAR SSERIE PK
    }
```
