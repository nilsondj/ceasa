# Domínio: Trocas, Devoluções e Garantias — Sistema GAN

> Documento reconstruído a partir do uso real do código-fonte xHarbour/Harbour (`grep -rniE "alias->[a-z]"` sobre ~1436 `.prg` na raiz de
> `C:\Users\119447631\fontesgan\PROBLEMASEMELHORIAS\gan2`) e cruzado com o arquivo consolidado de análises técnicas já validadas em
> produção (`docs-claude\appendix\_consolidado_analises_legadas.md`, seções `REFERENCIA_COLUNAS_ORACLE` e `MAPEAMENTO_TECNICO_TROCAS`,
> arquivos-fonte `ANALISE_MODULO_TROCAS_GAN.md` e `RELATORIO_TROCAS_TECNICO.md` nele embutidos).
>
> Convenções:
> - **Fonte "Consolidado"**: campo/tipo confirmado no arquivo `_consolidado_analises_legadas.md` (DDL validado em produção AIX/Oracle).
> - **Fonte "Código"**: campo identificado via grep no `.prg`, tipo inferido pelo padrão de uso (`Str(x,N)`, `CToD`/`DTOS`, `.T./.F.`, etc.).
> - **[INFERÊNCIA]**: tipo/precisão não confirmados por DDL, apenas deduzidos do uso no código.
> - Todas as tabelas abaixo são abertas via `tb("nome")` (rotina padrão GAN de abertura de tabela real Oracle) — **nenhuma delas é tabela
>   temporária local** (`DbCreate` local não foi encontrado para nenhum destes 16 nomes).

---

## FTROCAS
**Propósito de negócio:** Cabeçalho da "Ficha de Troca/Devolução/Cancelamento". É o registro mestre de todo o processo de pós-venda:
troca de produto, devolução de mercadoria e cancelamento de NF de venda. Criada a partir de uma NF de venda original (`FRSAID`), evolui
por um fluxo de status (`RFLAG`) até a geração de NF de devolução/entrada (`ERENT`/`FTROCAS_NF`) e, quando aplicável, de uma Ordem de
Retirada/Coleta (`FTROCAS_ORM`).
**Prefixo de campos:** `R`
**Chave de consulta / índice principal:**
- Order 1: `REMP(1) + RFIL(2) + RPED(7) + RTAB(2)` — busca pela ficha a partir da chave do pedido (`bi_relatorio_coleta.prg:599`,
  função `PegaNF_TP`).
- Order 2: `REMP(1) + RFICH(9)` — busca pela ficha pelo seu número (`acc_liberaorm.prg:11,48`, `cancela_orm.prg:60`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REMP | NUMBER(1) | NOT NULL | Empresa | Consolidado |
| RFICH | NUMBER(9) | NOT NULL | Número da ficha (gerado por `PegaID("TROCAS")`) | Consolidado |
| RFIL | CHAR(2) | | Filial | Consolidado |
| RPED | NUMBER(7) | | Pedido de origem | Consolidado |
| RTAB | CHAR(2) | | Tabela de venda do pedido | Consolidado |
| RFILTB | CHAR(2) | | Filial da tabela | Consolidado |
| RTIP | CHAR(1) | | Tipo da ficha: `T`=Troca, `C`=Cancelamento, `D`=Devolução | Código (`trocas.prg:4067`) |
| RTIP_TROCA | NUMBER(2) | | Subtipo — ver tabela de domínio abaixo | Consolidado + Código (`trocas.prg:3690-3701`) |
| RMOTIVO | NUMBER(2) | | Código do motivo (FK `FTROCAS_MT.MCOD`) | Consolidado |
| ROCOR | CHAR(2) | | Código de ocorrência (FK `FC_OCORR`) | Consolidado |
| RVEND | CHAR(7) | | Vendedor | Consolidado |
| RFICH_TAB | CHAR(2) | | Tabela vinculada à ficha | Consolidado |
| RFICH_FIL | CHAR(2) | | Filial vinculada à ficha (usada em regras por filial, ex. `_FIL_CONF_NSERIE`) | Consolidado |
| RFICH_VEND | CHAR(7) | | Vendedor vinculado à ficha | Consolidado |
| ROBS1 / ROBS2 / ROBS3 | VARCHAR2(72) | | Observações livres | Consolidado |
| RCLI | CHAR(7) | | Cliente (FK `SCADGER.RCOD`) | Consolidado |
| RNFORI | NUMBER(6) | | Número da NF de venda original (FK `FRSAID.SNUMDOC`) | Consolidado |
| RSERIE | CHAR(2) | | Série da NF original | Consolidado |
| RDT | DATE | | Data de abertura da ficha | Consolidado |
| RFLAG | CHAR(1) | | Status — ver tabela de domínio abaixo | Consolidado + Código |
| RORM | NUMBER(6) | | Número da ORM associada (FK `FTROCAS_ORM.RORM`) | Consolidado |
| RET_DT | DATE | | Data de retorno/entrada da mercadoria (coleta) | Consolidado (`RET_DT`) |
| RD_RUA | VARCHAR2(10) | | Rua/endereço de estoque de destino da mercadoria devolvida | Consolidado |
| RCT_VR | NUMBER(15,2) | | Valor de crédito gerado pela troca/devolução | Consolidado |
| RPROC | LOGICAL(1) | | Indica se o processo foi finalizado (`.T.`/`.F.`) | Código (`trocas.prg:9759`, `ganlib2/3`) |
| RDTALTERA | DATE | | Data da última alteração | Código (`trocas.prg:9759`) |
| RDTCOLETA | DATE | [INFERÊNCIA] | Data agendada/realizada da coleta | Código |
| RTIP_TROCA | ver acima | | | |
| RTIP | ver acima | | | |
| RDOASAC | CHAR(1) | | Indica autorização do fabricante para troca (DOA/SAC): `S`=Sim, `N`=Não | Código (`trocas.prg:4821,5373`) |
| RPROTDOA | VARCHAR2(?) [INFERÊNCIA] | | Número do protocolo de autorização do fabricante (DOA/SAC) | Código (`trocas.prg:4229,5374`) |
| RCONFER | CHAR(?) [INFERÊNCIA] | | Usuário/conferente que confirmou a entrada no estoque | Código (`trocas.prg:12108`) |
| RCONFERIDO | LOGICAL(1) | | Flag de conferência de número de série concluída | Código (`trocas.prg:3731,18676,20961`) |
| RCID | NUMBER(6) [INFERÊNCIA] | | Código da cidade (FK `SCADCID`) | Código (`trocas.prg:4961,18270,19518`) |
| REMIT | CHAR(?) [INFERÊNCIA] | | Usuário que gerou a ficha ("gerado por") | Código (`trocas.prg:5719`) |
| RAPROV | CHAR/DATE [INFERÊNCIA] | | Marca de aprovação (preenchido quando a ficha foi aprovada) | Código (`trocas.prg:3738,5734,17890...`) |
| RNIOAPROV | LOGICAL/CHAR [INFERÊNCIA] | | Aprovação NIO (Não Instalado/Optante) | Código |
| RNIOUSER | CHAR(?) [INFERÊNCIA] | | Usuário responsável pelo NIO | Código (`trocas.prg:18252`) |
| RAPRES_NF | CHAR(1) | | Indica se NF foi apresentada: `N`=Não | Código (`trocas.prg:5662,5701`) |
| RGER | [INFERÊNCIA] | | Campo de geração (uso pontual, não plenamente confirmado) | Código |
| RGER_CD | [INFERÊNCIA] | | Campo relacionado a CD (Centro de Distribuição) | Código |
| RQP | [INFERÊNCIA] | | "Quem Paga" — relacionado a `RESP_QP` de `FTROCAS_BI` | Código |
| RFORARE GRA (RFORAREGRA) | LOGICAL [INFERÊNCIA] | | Indica ficha fora da regra padrão | Código |
| RPERDAFRETE | LOGICAL(1) | | Indica perda de frete (cálculo de crédito de concessão) | Código (`trocas.prg:7543`) |
| RNOVOCANC | [INFERÊNCIA] | | Flag de novo fluxo de cancelamento | Código |
| RMAIL_EST | LOGICAL(1) | | Indica se e-mail para o Estoque já foi enviado | Código (`trocas.prg:18683`) |
| RMAIL_SAC | LOGICAL(1) | | Indica se e-mail para o SAC já foi enviado | Código (`trocas.prg:18367`) |
| RFLAGCTB | CHAR(1) [INFERÊNCIA] | | Flag de contabilização | Código |
| RTF_DEF / RTF_DESC / RTF_MUSO | [INFERÊNCIA] | | Campos de "Termo de Fiscalização/Ficha Técnica": defeito, descrição, mau uso | Código (`trocas.prg:4302-4447`) |
| RAV_* (RAV_AVARIA, RAV_COMPL, RAV_CUSER, RAV_DEF, RAV_DESC, RAV_EMBAL, RAV_LACRE, RAV_SERIE, RAV_TRMESM, RAV_USOU) | [INFERÊNCIA] | | Bloco de campos de "Avaria" preenchido na conferência/recebimento (avaria, embalagem, lacre, mau uso, etc.) — paralelo ao bloco `RET_*` | Código (`trocas.prg:4302-4447`) |
| RET_AVARIA / RET_COMPL / RET_DESC / RET_EMBAL / RET_LACRE / RET_USER | [INFERÊNCIA] | | Bloco de campos de retorno/coleta (avaria, complemento, descrição, embalagem, lacre, usuário) | Código (`trocas.prg`) |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo Oracle (uso interno de migração) | Consolidado |

**Domínio RTIP (Tipo da ficha)** — fonte: comentário em `trocas.prg:4067`
| Valor | Significado |
|---|---|
| `T` | Troca |
| `C` | Cancelamento |
| `D` | Devolução |

**Domínio RTIP_TROCA (Subtipo)** — fonte: comentário literal em `trocas.prg:3690-3701`
| Código | Descrição |
|---|---|
| 1 | Troca — NF não expedida |
| 2 | Troca — com entrega do produto nesta unidade |
| 3 | Troca — com coleta |
| 4 | Cancelamento — NF não expedida |
| 5 | Cancelamento — com entrega do produto nesta unidade |
| 6 | Cancelamento — com coleta |
| 7 | Devolução no ato da entrega |
| 8 | Devolução — troca de nota fiscal |
| 9 | Troca de mercadoria não retirada pelo cliente |
| 10 | Cancelamento de mercadoria não retirada pelo cliente |

**Domínio RFLAG (Status)** — fonte: código em `trocas.prg` (linhas 4927, 5092, 6044, 9759, 17902, 18236, 20427, 20937, 21010)
| Valor | Significado |
|---|---|
| `N` | Bloqueado / Não liberado |
| `L` | Liberado |
| `C` | Em Coleta (aguardando entrada da mercadoria) |
| `O` | Aguardando Conferência (de número de série) |
| `F` | Finalizado / Processado |
| (outro/branco) | Em Processo |

### Relacionamentos
- `RCLI` → `SCADGER.RCOD` — cliente titular da ficha.
- `RNFORI + RSERIE + RFIL + REMP` → `FRSAID.SNUMDOC + SSERIE + SFIL + SEMP` — NF de venda original que originou a troca/devolução.
- `REMP + RFICH` → `FTROCAS_CP.CEMP + CFICH` — itens da ficha (1:N).
- `REMP + RFICH` → `FTROCAS_D.DEMP + DFICHA` — números de série capturados dos itens (1:N).
- `REMP + RFICH` → `FTROCAS_ORM.REMP + RFICH` — ordem(ns) de retirada/coleta geradas (1:N).
- `RORM` → `FTROCAS_ORM.RORM` — atalho direto para a última ORM gerada.
- `RMOTIVO` → `FTROCAS_MT.MCOD` — motivo da troca/devolução.
- `ROCOR` → `FC_OCORR` — ocorrência.
- `REMP + RPED + RFIL + RTAB` → `FCARPED.CEMP + CPED + CFIL + CTAB` — pedido de origem (para devolução com geração de novo pedido, cliente PF).
- Indiretamente (via `FTROCAS_NF`/`ERENT`) → `ERENT` (remito de entrada) quando cliente Pessoa Jurídica.
- Indiretamente → `FRSDV` (devoluções parciais já registradas contra a mesma NF/produto), usada em `verif_s2()` para validar saldo disponível.
- `RCID` → `SCADCID` — cidade.

### Rotinas .prg relevantes
- `trocas.prg` — programa principal do módulo de trocas/devoluções (função MAIN); concentra ~90% da lógica de negócio de `FTROCAS`, `FTROCAS_CP`, `FTROCAS_D`, `FTROCAS_NF`. Ponto de entrada de todo o fluxo: seleção da NF origem → criação da ficha → captura de itens/motivos/números de série → geração da NF de devolução/ORM → finalização.
- `cancela_orm.prg` — cancela uma ORM vinculada à ficha e reverte efeitos colaterais (estorno de `TCREC`, `ERENT`, `EDEVPROD`).
- `acc_liberaorm.prg` — libera uma ORM/ficha bloqueada.
- `cor_tp.prg` — baixa o contas a receber (`TCREC`) de devoluções que geraram crédito usado como forma de pagamento "TP" em nova compra.
- `bi_relatorio_coleta.prg` — relatório/exportação BI de coletas, navega `FTROCAS` → `FTROCAS_ORM` → `EDEVPROD`.
- `lib_bi.prg` — biblioteca de funções para exportação ao ClickView (BI), grava a tabela achatada `FTROCAS_BI`.
- `rel_ormpend.prg` — relatório de ORMs pendentes.

### Observações / Inferências assumidas
- O DDL do consolidado (Anexo A) lista um subconjunto menor de colunas (14 campos); a lista acima foi **ampliada** com todos os campos
  efetivamente referenciados via `ftrocas->campo` no código-fonte atual — muitos não constavam no DDL histórico (ex.: `RCONFERIDO`,
  `RDOASAC`, `RPROTDOA`, os blocos `RAV_*`/`RET_*`, `RMAIL_EST/SAC`). Tipos desses campos não têm DDL confirmado e foram marcados
  `[INFERÊNCIA]`.
  - Em `gan_1.prg:55440-55461` e `lib_bi.prg:4143-4189` o alias `ftrocas` é usado para ler campos `CDV`, `CEMP`, `CFICH`, `CDVTIP`,
    `CDVUNIT` (prefixo `C`, próprios de `FTROCAS_CP`). Isso indica que, nessas rotinas específicas, a área de trabalho aberta com o nome
    lógico `ftrocas` foi, na verdade, associada à estrutura de `FTROCAS_CP` (alias diferente do nome físico da tabela é permitido em
    Clipper/xHarbour via `USE ... ALIAS`). **Não tratar esses campos como pertencentes ao cabeçalho `FTROCAS`.**
- Não foi encontrado no código um campo de valor total (`RVALOR`) nem de impostos agregados em `FTROCAS` — confirma observação do
  consolidado de que os valores são calculados a partir dos itens (`FTROCAS_CP`).

---

## FTROCAS_CP
**Propósito de negócio:** Itens da ficha de troca/devolução — cada linha liga um produto da NF original (bloco `CNF*`) ao produto
devolvido/trocado (bloco `CDV*`), com sua quantidade.
**Prefixo de campos:** `C`
**Chave de consulta / índice principal:**
- Order 1: `CEMP(1) + CFICH(9) + CNFCOD(14)` — item por produto da NF original (`ganlib3.prg:36537,36841`, `gan_1.prg:38826`).
- Order 3: `CEMP(1) + CFIL(2) + CDV(9) [+ CDVTIP(2) + CDVSERIE(2)]` — busca por documento de devolução (`ganlib2.prg:6289-6290`,
  `ganlib3.prg:32310`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CEMP | NUMBER(1) | NOT NULL | Empresa | Consolidado |
| CFICH | NUMBER(9) | NOT NULL | Número da ficha (FK `FTROCAS.RFICH`) | Consolidado |
| CFIL | CHAR(2) | | Filial | Consolidado |
| CPED | NUMBER(7) | | Pedido | Consolidado |
| CTAB | CHAR(2) | | Tabela | Consolidado |
| NFTIP | CHAR(2) [INFERÊNCIA] | | Tipo de documento da NF original | Código |
| CNF | NUMBER(6) [INFERÊNCIA] | | Número da NF original | Código |
| CNFSERIE | CHAR(2) [INFERÊNCIA] | | Série da NF original | Código |
| CNFCOD | VARCHAR2(14) | NOT NULL (parte da PK) | Código do produto na NF original | Consolidado |
| CNFUNIT | NUMBER(12,2) | | Valor unitário na NF original | Consolidado |
| CDVTIP | CHAR(2) | | Tipo do documento de devolução/troca | Consolidado |
| CDV | NUMBER(9) | | Número do documento de devolução | Consolidado |
| CDVSERIE | CHAR(2) | | Série do documento de devolução | Código (visto em `caixa_lib.prg`, índice `IDX_FTROCAS_CP_02`) |
| CDVCOD | CHAR(14) [INFERÊNCIA] | | Código do produto de devolução (pode diferir do original em troca) | Código |
| CDVUNIT | NUMBER(12,2) | | Valor unitário do produto de devolução | Consolidado |
| CQTE | NUMBER(5) | | Quantidade | Consolidado |
| CENTR | [INFERÊNCIA] | | Campo de "entrada" (uso pontual) | Código |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo Oracle | Consolidado |

### Relacionamentos
- `CEMP + CFICH` → `FTROCAS.REMP + RFICH` — cabeçalho da ficha (N:1).
- `CNFCOD` → `ECADMAT` — cadastro de produto (item original).
- `CDVCOD` → `ECADMAT` — cadastro de produto (item de devolução, quando há troca de produto).
- `CEMP + CFIL + CDV + CDVSERIE` → possível vínculo com `FRSDV`/`ERENT` (documento de devolução gerado).

### Rotinas .prg relevantes
- `trocas.prg` — captura e grava os itens da ficha.
- `cor_tp.prg` — usa `FTROCAS_CP` para localizar item ao processar baixa de "TP" (crédito usado como forma de pagamento).
- `gan_5d.prg` — usa `FTROCAS_CP` (`CEMP`, `CFICH`) para relacionar número de série (`FTROCAS_D`).
- `ganlib2.prg`, `ganlib3.prg` — funções auxiliares de consulta/validação de itens de troca.

### Observações / Inferências assumidas
- **Divergência entre documentos legados**: uma das análises anteriores dentro do consolidado (seção "Dicionário de Entidades") descreve
  uma tabela **`FTROCAS_IT`** com prefixo `N` (`NEMP, NFIL, NFICHA, NCODCLI, NCODPRO`) para os itens da ficha. O grep exaustivo no
  código-fonte atual **não encontrou nenhuma referência ao alias `ftrocas_it`** — apenas `ftrocas_cp`, com prefixo `C`. É provável que
  `FTROCAS_IT` seja um nome usado em uma versão diferente do sistema ou um erro de nomenclatura naquela análise anterior; o código-fonte
  real e validado aqui usa exclusivamente `FTROCAS_CP`. Recomenda-se tratar `FTROCAS_CP` como a tabela real e desconsiderar `FTROCAS_IT`
  até confirmação em DDL Oracle direto.

---

## FTROCAS_ORM
**Propósito de negócio:** Ordem de Retirada/Coleta de Mercadoria (ORM) — controla a logística reversa: agendamento da coleta do produto
devolvido na casa do cliente, transportadora responsável, vínculo com pedido/NF "TP" (troca por crédito) e com a NF fiscal de saída "S2"
(nota de simples remessa/retorno emitida para acompanhar a coleta).
**Prefixo de campos:** `R`
**Chave de consulta / índice principal:**
- Order 1: `REMP(1) + RORM(6)` — busca direta pela ORM (`acc_liberaorm.prg:41,50`, `bi_relatorio_coleta.prg:605`).
- Order 2: `REMP(1) + RFICH(9)` — busca das ORMs de uma ficha (consolidado, `Anexo B`).
- Order 3: `REMP(1) + RKEYPED_TP(20)` — busca por chave de pedido TP (`caixa_lib.prg:21697,21711,36976`).
- Order 4: `REMP(1) + RKEYNF_TP(11)` — busca por chave de NF TP (consolidado, `Anexo B`).
- Order 5 *(índice adicional, não documentado no DDL do consolidado)*: `DTOS(RDT_ORM) + REMP(1) + RFILNFS2` — usado para relatórios
  (`rel_ormpend.prg`, comentário `BDINDEX`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REMP | NUMBER(1) | NOT NULL | Empresa | Consolidado |
| RORM | NUMBER(6) | NOT NULL | Número da ORM | Consolidado |
| RFIL | CHAR(2) | | Filial | Consolidado |
| RFICH | NUMBER(9) | | Ficha de origem (FK `FTROCAS.RFICH`) | Consolidado |
| RCLI | CHAR(7) | | Cliente | Consolidado |
| RSEQENDER | NUMBER(3) | | Sequência do endereço de coleta do cliente | Consolidado |
| RUSUARIO | CHAR(10) | | Usuário que gerou a ORM | Consolidado |
| RDT_ORM | DATE | | Data de geração da ORM | Consolidado |
| RCODTRANSP | CHAR(7 ou 10) | | Código da transportadora | Consolidado (grep mostra `CHAR(10)` em outra ocorrência do DDL) |
| RTRANSP | CHAR(30 ou 40) | | Nome da transportadora | Consolidado |
| RKEYPED_TP | CHAR(20 ou 23) | | Chave do pedido de troca por crédito (TP) | Consolidado |
| RKEYNF_TP | CHAR(11) | | Chave da NF de troca por crédito (TP) | Consolidado |
| RFILNFS2 | CHAR(2) | | Filial da NF "S2" (remessa/retorno da coleta) | Consolidado |
| RNFS2 | NUMBER(6) | | Número da NF "S2" | Consolidado |
| RSERIE | CHAR(2) | | Série da NF (original ou S2, conforme contexto) | Consolidado |
| RNFORI | NUMBER(6) [INFERÊNCIA] | | Número da NF original (campo citado no dicionário do consolidado) | Consolidado |
| RCANC | NUMBER(1)/LOGICAL(1) | | Indicador de cancelamento da ORM (0/1 ou lógico) | Consolidado |
| RDTCANC | DATE | | Data do cancelamento | Consolidado (confirmado em comentário `cancela_orm.prg`) |
| RUSER | CHAR(10) | | Usuário que cancelou | Consolidado (confirmado em comentário `cancela_orm.prg`) |
| RFLAGCTB | CHAR(1) [INFERÊNCIA] | | Flag de contabilização | Código |
| RFLAGCTBCL | CHAR(1) [INFERÊNCIA] | | Flag de contabilização (cliente?) | Código |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo Oracle | Consolidado |

### Relacionamentos
- `REMP + RFICH` → `FTROCAS.REMP + RFICH` — ficha de origem (N:1).
- `REMP + RORM` → `FTROCAS_OCP.REMP + RORM` — itens da ORM (1:N, citado no consolidado; alias não confirmado neste grep pois fora do
  escopo solicitado).
- `REMP + RFICH + RCLI` → `FTROCAS_NF.NEMP + NFIL + NFICHA + NCODCLI` — NF de devolução PJ vinculada (`ganlib2.prg:29186`,
  `trocas.prg:13639`).
- `RKEYPED_TP` → chave de pedido usado como "Troca por Crédito" em nova venda.
- `RKEYNF_TP` → chave de NF gerada usando o crédito da troca.
- `RCLI` → `SCADGER.RCOD`.
- `RCODTRANSP` → cadastro de transportadoras.

### Rotinas .prg relevantes
- `cancela_orm.prg` — cancela a ORM (grava `RCANC`, `RUSER`, `RDTCANC`) e reverte efeitos (estoque, `TCREC`, `ERENT`).
- `acc_liberaorm.prg` — libera ORM/ficha.
- `rel_ormpend.prg` — relatório de ORMs pendentes de coleta (usa índice 5 por data).
- `ganlib2.prg` — grande volume de lógica de geração/consulta de ORM e vínculo com `FTROCAS_NF`.
- `caixa_lib.prg` — vínculo de ORM com pedido/NF "TP" no fechamento de caixa (crédito de troca usado como pagamento).
- `bi_relatorio_coleta.prg` — relatório de coletas.

### Observações / Inferências assumidas
- Alguns campos (`RCODTRANSP`, `RTRANSP`) aparecem com tamanhos diferentes em partes distintas do consolidado (CHAR(7)/CHAR(30) vs.
  CHAR(10)/CHAR(40)); mantidos ambos como possibilidade, sem DDL Oracle direto para desambiguar.
- `FTROCAS_OCP` (itens da ORM) é citada nos relacionamentos do consolidado, mas **não está na lista de tabelas deste domínio** — não foi
  investigada em profundidade aqui.

---

## FTROCAS_BI
**Propósito de negócio:** Tabela/visão **achatada (desnormalizada) de relatório**, usada exclusivamente para exportação de dados de
trocas/devoluções para a ferramenta de BI (ClickView). Junta em uma única linha informações de ficha, produto, filial, autorização,
motivo e classificação tributária — não é uma tabela transacional normalizada como as demais.
**Prefixo de campos:** nenhum prefixo fixo (nomes descritivos em minúsculas — típico de `Tb("FTROCAS_BI", ...)` / `Query(...)`
gerando colunas com nome livre).
**Chave de consulta / índice principal:** Order 1: sem chave (`ftrocas_bi->(DbSeek("",.t.))` em `lib_bi.prg:3888` — varredura total).
Order 2: `NUM_FICHA(9) + PRODUTO [+ SERIE]` (`ganlib2.prg:6310-6313`, `lib_bi.prg:3969,4325`: `DbSeek(Str(ftrocas->rfich,9)+cProd[+cSerie])`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NUM_FICHA | NUMBER(9) [INFERÊNCIA] | | Número da ficha (equivalente a `FTROCAS.RFICH`) | Código |
| FILIAL | CHAR(2) [INFERÊNCIA] | | Filial | Código |
| FILIAL_NOM | VARCHAR2 [INFERÊNCIA] | | Nome da filial | Código |
| TIPO | CHAR [INFERÊNCIA] | | Tipo da ficha (T/C/D) | Código |
| TIPO_FICHA | [INFERÊNCIA] | | Classificação da ficha | Código |
| CODTIPO | [INFERÊNCIA] | | Código do tipo (numérico, correlato a `RTIP_TROCA`) | Código |
| DATA | DATE [INFERÊNCIA] | | Data da ficha | Código |
| DATA_ALTER | DATE [INFERÊNCIA] | | Data de alteração | Código |
| DATA_DEV | DATE [INFERÊNCIA] | | Data da devolução | Código |
| PRODUTO | CHAR(14) [INFERÊNCIA] | | Código do produto | Código |
| DESCR_PROD | VARCHAR2 [INFERÊNCIA] | | Descrição do produto | Código |
| CLASSE / LINHA / FABRICANTE | [INFERÊNCIA] | | Classificação de mercadoria do produto | Código |
| SERIE | [INFERÊNCIA] | | Número de série do produto | Código |
| NOTA | [INFERÊNCIA] | | Número da nota fiscal | Código |
| NF_DEV | [INFERÊNCIA] | | NF de devolução | Código |
| TIPO_NF | [INFERÊNCIA] | | Tipo de documento da NF | Código |
| VALOR | NUMBER [INFERÊNCIA] | | Valor da mercadoria/ficha | Código |
| MOTIVO / CODMOTIVO | [INFERÊNCIA] | | Motivo da troca/devolução (texto/código) | Código |
| DEFEITO | [INFERÊNCIA] | | Defeito relatado | Código |
| MAL_USO | LOGICAL [INFERÊNCIA] | | Indicador de mau uso | Código |
| CLASS_TRI / DESCR_TRI | [INFERÊNCIA] | | Classificação e descrição de triagem técnica | Código |
| AUTORIZADO | LOGICAL [INFERÊNCIA] | | Indica se a troca foi autorizada | Código |
| CARGO_AUT / LOGIN_AUT / NOME_AUT | [INFERÊNCIA] | | Dados de quem autorizou | Código |
| LOGIN / LOGIN_TST | [INFERÊNCIA] | | Usuário que processou / usuário de teste | Código |
| VENDEDOR / NOME_VEND | [INFERÊNCIA] | | Vendedor responsável | Código |
| CANAL | [INFERÊNCIA] | | Canal de venda | Código |
| ROMANEIO | [INFERÊNCIA] | | Número do romaneio de coleta | Código |
| RUA_ORIG / RUA_DEST / BOX_ORIG | [INFERÊNCIA] | | Endereço de estoque de origem/destino | Código |
| ENTREG_FIL / ENTREG_NOM | [INFERÊNCIA] | | Filial/nome de entrega | Código |
| TROCA_FIL / TROCA_NOME | [INFERÊNCIA] | | Filial/nome da troca | Código |
| TFORAREGRA | LOGICAL [INFERÊNCIA] | | Ficha fora da regra padrão (equivalente a `RFORAREGRA`) | Código |
| QUEMPAGA / RESP_QP / RESP_QPTRI | [INFERÊNCIA] | | Quem paga o custo da troca (equivalente a `RQP`) e responsável por triagem | Código |
| REGIONAL | [INFERÊNCIA] | | Regional da filial | Código |
| TABELA | [INFERÊNCIA] | | Tabela de venda | Código |

### Relacionamentos
- `NUM_FICHA` → `FTROCAS.RFICH` (fonte dos dados agregados nesta tabela de BI).
- `PRODUTO` → `ECADMAT` / `FTROCAS_D.DCODPRO`.

### Rotinas .prg relevantes
- `lib_bi.prg` — "Lib de funções para programas de exportação ferramenta BI ClickView"; grava/consulta `FTROCAS_BI` (200 referências,
  arquivo com maior concentração de uso).
- `ganlib2.prg` — grava campos de `FTROCAS_BI` a partir de `FTROCAS_D`/`FTROCAS` no fechamento do processo (linhas ~6280-6320).

### Observações / Inferências assumidas
- Como se trata de tabela de saída para BI, **grande parte dos campos não tem tipo/precisão confirmável apenas pelo uso** (não há
  aritmética ou `Str()` explícitos na maioria); todos os campos sem confirmação de tipo estão marcados `[INFERÊNCIA]`. Recomenda-se, ao
  reescrever o sistema, tratar `FTROCAS_BI` como uma *view materializada de relatório*, não como entidade transacional a ser normalizada.

---

## FTROCAS_NF
**Propósito de negócio:** Dados fiscais da Nota Fiscal de devolução emitida quando o cliente da ficha de troca é **Pessoa Jurídica**
(fluxo "6A" do processo, conforme consolidado) — concentra campos de impostos (ICMS, IPI, PIS, COFINS), chave de acesso NFe, transporte
e dados cadastrais das partes (CNPJ/IE emitente e destinatário).
**Prefixo de campos:** `N`
**Chave de consulta / índice principal:** Order 1: `NEMP(1) + NFIL(2) + NFICHA(9) [+ NCODCLI(7)]` (`ganlib2.prg:29186`,
`libcontabil.prg:2163`, `trocas.prg:13639` — todas buscando a partir de `FTROCAS_ORM.REMP/RFIL/RFICH[/RCLI]`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NEMP | NUMBER(1) | NOT NULL | Empresa | Código |
| NFIL | CHAR(2) | NOT NULL | Filial | Código |
| NFICHA | NUMBER(9) | NOT NULL | Ficha de origem (FK `FTROCAS.RFICH`) | Código |
| NCODCLI | CHAR(7) | | Cliente | Código |
| NFILDV | CHAR(2) [INFERÊNCIA] | | Filial de devolução | Código |
| NSERIE | CHAR(2) [INFERÊNCIA] | | Série da NF | Código |
| NDOCEXT | NUMBER [INFERÊNCIA] | | Documento externo (número da NF/remito, espelha `ERENT.TDOCEXT`) | Código |
| NTIPDOC | CHAR(2) [INFERÊNCIA] | | Tipo de documento | Código |
| NDTEMI | DATE [INFERÊNCIA] | | Data de emissão | Código |
| NNOP | CHAR [INFERÊNCIA] | | Natureza da operação | Código |
| NCNPJ | CHAR(14) [INFERÊNCIA] | | CNPJ do emitente | Código |
| NCNPJDEST | CHAR(14) [INFERÊNCIA] | | CNPJ do destinatário | Código |
| NIE | VARCHAR2 [INFERÊNCIA] | | Inscrição Estadual do emitente | Código |
| NIEDEST | VARCHAR2 [INFERÊNCIA] | | Inscrição Estadual do destinatário | Código |
| NCHAVE_NFE | VARCHAR2(44) [INFERÊNCIA, por analogia a `ERENT.TCHAVE_NFE`] | | Chave de acesso da NFe | Código |
| NVRICMS / NVRIPI / NVRPIS / NVRCOFINS | NUMBER(14,2 ou 10,2) [INFERÊNCIA] | | Valores de impostos | Código |
| NBICMS / NBIPI | NUMBER [INFERÊNCIA] | | Bases de cálculo de ICMS/IPI | Código |
| NCCUSTO | NUMBER [INFERÊNCIA] | | Centro de custo | Código |
| NENTRADA | [INFERÊNCIA] | | Indicador/nº de entrada gerada | Código |
| NFATURA | [INFERÊNCIA] | | Fatura vinculada | Código |
| NMOVEST | [INFERÊNCIA] | | Indicador de movimento de estoque | Código |
| NDESPAC / NTRANSP / NPLACA / NHRCHEGADA | [INFERÊNCIA] | | Dados de transporte (despachante, transportadora, placa, hora de chegada) | Código |
| NEMISINT | LOGICAL [INFERÊNCIA] | | Indica emissão por integração | Código |

### Relacionamentos
- `NEMP + NFIL + NFICHA [+ NCODCLI]` → `FTROCAS_ORM.REMP + RFIL + RFICH [+ RCLI]` — origem da NF (N:1).
- `NEMP + NFIL + NDOCEXT + NSERIE` → `ERENT.TEMP + TFIL + TDOCEXT + TSERIE` — remito de entrada gerado a partir desta NF (consolidado,
  seção 2.3 "Campos de Ligação Críticos").
- `NCNPJDEST` → `SCADGER.RCGC` (cliente PJ).

### Rotinas .prg relevantes
- `trocas.prg` — geração da NF de devolução para cliente PJ (função `entradaPJ`, conforme fluxo descrito no consolidado, seção
  "6A. CLIENTE PESSOA JURÍDICA").
- `ganlib2.prg` — consulta/vínculo de `FTROCAS_NF` a partir de `FTROCAS_ORM`.
- `libcontabil.prg` — contabilização vinculada à NF de devolução PJ.

### Observações / Inferências assumidas
- A maioria dos campos fiscais foi identificada apenas pela lista de nomes (grep `ftrocas_nf->campo`), sem contexto aritmético
  suficiente para confirmar precisão; tipos e tamanhos são estimativas por analogia a campos homônimos de `ERENT`/`FRSAID`.

---

## FTROCAS_D
**Propósito de negócio:** Captura os **números de série** dos produtos devolvidos/trocados na ficha (obrigatório para eletrônicos e
eletrodomésticos rastreáveis), usada também para validar duplicidade de série entre fichas.
**Prefixo de campos:** `D`
**Chave de consulta / índice principal:**
- Order 1: `DEMP(1) + DFICHA(9)` — série(s) de uma ficha (`ganlib3.prg:13666`, `ganlib2.prg:62823`).
- Order 2: `DCODPRO + DNRSERIE` (sem prefixo empresa/ficha — índice global por produto+série, usado para checar duplicidade entre fichas
  diferentes) (`ganlib2.prg:6280-6313,76478`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DEMP | NUMBER(1) | NOT NULL | Empresa | Código |
| DFICHA | NUMBER(9) | NOT NULL | Número da ficha (FK `FTROCAS.RFICH`) | Código |
| DCODPRO | CHAR(14) [INFERÊNCIA, por analogia a `CNFCOD`] | | Código do produto | Código |
| DNRSERIE | VARCHAR2 [INFERÊNCIA] | | Número de série do produto | Código |
| DNFORM | NUMBER(10) | | Número do "formulário de trocas" impresso (`Str(...,10)`) | Código (`trocas.prg:12826,19940,20063`) |
| DNUM_FICHA | NUMBER(9) [INFERÊNCIA] | | Vínculo com número de ficha técnica (`EATEC.ANUM_FICHA`) — usado quando o item passou por assistência técnica | Código (`trocas.prg:12170,12273`) |
| DOBS1 / DOBS2 / DOBS3 | VARCHAR2 [INFERÊNCIA] | | Observações sobre o item/série | Código |
| DUSER | CHAR(10) [INFERÊNCIA] | | Usuário que capturou a série | Código (`trocas.prg:19940`) |

### Relacionamentos
- `DEMP + DFICHA` → `FTROCAS.REMP + RFICH` (N:1).
- `DCODPRO + DEMP + DFICHA` → `FTROCAS_CP.CNFCOD/CEMP/CFICH` — vínculo com o item correspondente (`gan_5d.prg:53331,54046`:
  `DbSeek(Str(ftrocas_cp->cemp,1)+Str(ftrocas_cp->cfich,9)+cCodProdTroc)`).
- `DNUM_FICHA` → `EATEC.ANUM_FICHA` — ficha técnica de assistência (quando aplicável).
- Índice global `DCODPRO+DNRSERIE` é usado para impedir que o mesmo número de série seja capturado em duas fichas diferentes
  simultaneamente (controle de duplicidade/fraude).

### Rotinas .prg relevantes
- `trocas.prg` — captura de números de série durante o preenchimento da ficha (tela de itens).
- `gan_5d.prg` — validação de série ao localizar produto trocado.
- `ganlib2.prg` — validação de duplicidade de série entre fichas (linhas ~6280-6320, também grava `FTROCAS_BI`).
- `lib_bi.prg` — usa `FTROCAS_D` para localizar produto/série ao montar a exportação BI.

### Observações / Inferências assumidas
- `DFORM`/`DNFORM`: grep mostrou apenas `dnform` (não `dform`) — confirmado como nome real do campo.
- Não há `SR_RECNO` observado nas ocorrências grepadas para esta tabela (pode existir mas não foi referenciado nas rotinas
  encontradas).

---

## FRSDV
**Propósito de negócio:** Registra cada **devolução parcial** de item de uma NF de venda (`FRSAID`) — controla quanto de cada produto de
uma NF já foi devolvido, permitindo calcular o saldo ainda disponível para nova devolução/troca (função `verif_s2()` em `trocas.prg`).
Pode ser gerada tanto pelo módulo de trocas (`FTROCAS_CP`) quanto por outros fluxos de venda futura (VF) / backorder.
**Prefixo de campos:** `DV`
**Chave de consulta / índice principal:**
- Order 1: `DVEMP(1) + DVFIL(2) + DVNFVEN(6) + DVSERIEVEN(2)` — devoluções de uma NF de venda (`acc_extrai_pedvf.prg:296`,
  `cancela_orm.prg:733`).
- Order 3: `DVEMP(1) + DVFIL(2) + DVNFVEN(6) + DVSERIEVEN(2) + DVCOD(14)` — devoluções de um produto específico de uma NF
  (`export2site.prg:633`, confirmado também no consolidado: `WHERE dvemp=? and dvfil=? and dvnfven=? and dvserieven=? and dvcod=?`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DVEMP | NUMBER(1) | NOT NULL | Empresa | Consolidado |
| DVFIL | CHAR(2) | NOT NULL | Filial | Consolidado |
| DVNUM | NUMBER(6) | | Número do próprio documento de devolução | Consolidado |
| DVDT | DATE | | Data da devolução | Consolidado |
| DVSERIE | CHAR(2) | | Série do documento de devolução | Consolidado |
| DVCLI | CHAR(7) | | Cliente | Consolidado |
| DVPED | NUMBER(7) | | Pedido | Consolidado |
| DVTAB | CHAR(2) | | Tabela | Consolidado |
| DVNFVEN | NUMBER(6) | NOT NULL | Número da NF de venda original (FK `FRSAID.SNUMDOC`) | Consolidado |
| DVSERIEVEN | CHAR(2) | NOT NULL | Série da NF de venda original (FK `FRSAID.SSERIE`) | Consolidado |
| DVUSER | CHAR(10) | | Usuário que registrou a devolução | Consolidado |
| DVCOD | CHAR(14) | | Código do produto devolvido | Consolidado |
| DVQTE | NUMBER(5) | | Quantidade devolvida | Consolidado |
| DVUNIT | NUMBER(12,2) | | Valor unitário | Consolidado |
| DVREM | NUMBER(9) [INFERÊNCIA] | | Número de remessa vinculada | Consolidado |
| DVVEND | CHAR(7) | | Vendedor | Consolidado |
| DVDTVEN | DATE | | Data da venda original | Consolidado |
| DVFILENTR | CHAR(2) | | Filial de entrada da mercadoria devolvida | Consolidado |
| SR_RECNO | NUMBER(15) | NOT NULL | RecNo Oracle | Consolidado / Código |

### Relacionamentos
- `DVEMP + DVFIL + DVNFVEN + DVSERIEVEN` → `FRSAID.SEMP + SFIL + SNUMDOC + SSERIE` — NF de venda original (N:1).
- `DVCOD` → `ECADMAT` — produto devolvido.
- Usado em conjunto com `FRSCOMP.RSQTE` para calcular saldo disponível de devolução:
  `nSaldoDisponivel := frscomp->rsqte - SUM(frsdv->dvqte)` (consolidado, seção 4.1.1, função `verif_s2()`).
- `DVCLI` → `SCADGER.RCOD`.

### Rotinas .prg relevantes
- `trocas.prg` — grava `FRSDV` ao concluir uma devolução/troca; consulta em `verif_s2()` para travar devolução com saldo zerado.
- `gan_23f.prg` — módulo de faturamento/venda loja, consulta devoluções parciais no atendimento.
- `extrai_garantias.prg` — extração de dados de garantia cruza com devoluções parciais.
- `analise_sercon.prg` — análise de conciliação/serviços consulta `FRSDV`.
- `acc_extrai_pedvf.prg` — extração de pedidos "venda futura" (VF), relaciona devolução parcial ao pedido VF.
- `cancela_orm.prg` — ao cancelar ORM, verifica/reverte devoluções parciais associadas.

### Observações / Inferências assumidas
- Campos e tipos desta tabela têm alta confiança por estarem **integralmente confirmados no arquivo consolidado** (seção
  "TABELA: FRSDV", validada em produção AIX/Oracle 2026-04-28).

---

## EDEVPROD
**Propósito de negócio:** Fila de **pendência de entrada física no estoque** para produtos devolvidos: quando um remito de entrada
(`ERENT`) é lançado mas o sistema não encontra o correspondente lançamento de movimento de estoque (`EMOV`) para o item, o item é
registrado aqui para posterior reconciliação/entrada manual. Também alimenta o relatório de coleta/estoque BI.
**Prefixo de campos:** `D`
**Chave de consulta / índice principal:** Order 1: `DEMP(1) + DFIL(2) + DNFDEV(6) + DSERIE(2)` (`cancela_orm.prg:776`,
`emiss_nfcompl.prg:1548`, `ganlib5.prg:12887,12945`, `imp_rem.prg:52`) — todas as buscas usam a chave do remito de entrada
(`ERENT.TEMP/TFIL/TDOCEXT/TSERIE`, com filial convertida por `cFilEdevProd(cFil)`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| DEMP | NUMBER(1) | NOT NULL | Empresa (= `ERENT.TEMP`) | Código (`ganlib3.prg:11425`) |
| DFIL | CHAR(2) | NOT NULL | Filial de estoque (convertida por `cFilEdevProd()`) (= `ERENT.TFIL`) | Código |
| DNFDEV | NUMBER(6 ou 9) | NOT NULL | Número da NF de devolução/remito (= `ERENT.TDOCEXT`) | Código |
| DDTNF | DATE | | Data da NF (= `ERENT.TDTINT`) | Código |
| DMOV | CHAR(2) | | Tipo de movimento/documento (= `ERENT.TTIPDOC`) | Código |
| DCLI | CHAR(7) | | Cliente/fornecedor (= `ERENT.TFOR`) | Código |
| DCOD | CHAR(14) | | Código do produto (= `FRSCOMP.RSCOD`) | Código |
| DQTE | NUMBER(9,2) | | Quantidade pendente (= `FRSCOMP.RSQTE`) | Código |
| DUNIT | NUMBER(12,2 ou 12,4) | | Valor unitário (= `FRSCOMP.RSUNIT`) | Código |
| DICM | NUMBER(5,2) | | Alíquota de ICMS (= `FRSCOMP.RALIQICM`) | Código |
| DRUA | VARCHAR2 [INFERÊNCIA] | | Rua de estoque de destino (= `FRSCOMP.RSRUA`) | Código |
| DBOX | VARCHAR2 [INFERÊNCIA] | | Box de estoque (= `FRSCOMP.RSBOX`) | Código |
| DPED | NUMBER(7) | | Pedido vinculado (= `FRSAID.SPED`) | Código |
| DUSER | CHAR(10) [INFERÊNCIA] | | Usuário que gerou o registro pendente | Código |
| DTRANSP | VARCHAR2 [INFERÊNCIA] | | Transportadora (normalmente vazio na origem) | Código |
| DSERIE | CHAR(2) | | Série da NF (= `FRSCOMP.RSSERIE`) | Código |
| SR_RECNO | NUMBER(15) | | RecNo Oracle | Código |

### Relacionamentos
- `DEMP + DFIL + DNFDEV + DSERIE` → `ERENT.TEMP + TFIL + TDOCEXT + TSERIE` — remito de entrada que originou a pendência (N:1).
- `DCOD` → `FRSCOMP.RSCOD` — item da composição da NF de saída original que motivou a entrada.
- `DPED` → `FRSAID.SPED` — pedido vinculado.
- Consumida indiretamente pelo processo de troca/cancelamento (`cancela_orm.prg`) para reverter pendências ao cancelar uma coleta.

### Rotinas .prg relevantes
- `ganlib3.prg` — grava `EDEVPROD` quando o movimento de estoque (`EMOV`) correspondente a um item de `ERENT`/`FRSCOMP` não é
  encontrado (linhas ~11400-11470); função `GravaFilDevProd()` associada.
- `cancela_orm.prg` — busca e reverte pendências de `EDEVPROD` ao cancelar a ORM.
- `emiss_nfcompl.prg` / `emiss_nfcompl_new.prg` — emissão de NF complementar consulta `EDEVPROD`.
- `bi_relatorio_coleta.prg` — relatório de coletas cruza `EDEVPROD` com `FTROCAS`/`FTROCAS_ORM`.
- `imp_rem.prg` — importação de remitos consulta `EDEVPROD`.
- `rot_dir1.prg` — rotina batch de conferência ("confere dados de edevprod").
- `ganlib1.prg`, `ganlib5.prg` — geração/consulta adicional em fluxos de faturamento complementar.

### Observações / Inferências assumidas
- Em `gan_1.prg:55537` foi observado `edevprod->rcli` e em `bi_relatorio_coleta.prg:146` `edevprod->gnom` — campos que **não seguem o
  prefixo `D`** e não aparecem nas gravações via `DbAppend()` analisadas. É provável que, nessas rotinas específicas, `EDEVPROD` seja
  reaberta como resultado de uma consulta SQL com JOIN (via `Query()`/`QueryH()`) que traz campos de outras tabelas (`SCADGER.RCLI`,
  `GANEMP.GNOM`) sob o mesmo alias lógico — **não tratar como colunas físicas da tabela `EDEVPROD`**.
- Função auxiliar `cFilEdevProd(cFil)` (citada no consolidado) converte o código de filial da venda para o código de filial usado como
  chave em `EDEVPROD` — sugere que a tabela é compartilhada/centralizada por um subconjunto de filiais (CDs), não uma tabela por
  filial.

---

## FDEVFOR
**Propósito de negócio:** Tabela de **relatório/staging "Devolução ao Fornecedor" (T1)** — consolida, de forma achatada e append-only,
os dados de devolução de mercadoria comprada de fornecedor (quantidade faturada, entregue, devolvida, em falta, com avaria) cruzados com
a NF de devolução emitida pela loja/CD ao fornecedor. Alimentada a partir de outra tabela auxiliar (`PDEVFOR`) ao emitir a NF de
devolução de compra.
**Prefixo de campos:** nenhum prefixo fixo (nomes descritivos).
**Chave de consulta / índice principal:** Order 2 observado em `gan_1.prg:77655` (`fdevfor->(DbSetOrder(2))`, chave não totalmente
confirmada); Order 1 usado em `gan_supply.prg:19623`:
`SCADGER->RCOD + STR(<algo>,9) + <serie/tipo>`. Também localizado via `DbSeek(hRegtp:tfor + Str(hRegtp:tdocext,6 ou 9) + <recod>)` em
`ext_ent_sai*.prg` — sugerindo chave por **fornecedor + documento externo + código do produto**.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| FILIAL | CHAR(2) [INFERÊNCIA] | | Filial | Código (`gan_2.prg:15536`) |
| NF_COMPRA | NUMBER [INFERÊNCIA] | | Número da NF de compra original | Código |
| FORNECEDOR | CHAR(7) [INFERÊNCIA] | | Código do fornecedor | Código |
| RAZSOCIAL | VARCHAR2 [INFERÊNCIA] | | Razão social do fornecedor | Código |
| CODPRO | CHAR(14) [INFERÊNCIA] | | Código do produto | Código |
| DESCRPROD | VARCHAR2 [INFERÊNCIA] | | Descrição do produto | Código |
| VR_UNIT | NUMBER(12,2) [INFERÊNCIA] | | Valor unitário | Código |
| QTD_FAT | NUMBER [INFERÊNCIA] | | Quantidade faturada na compra | Código |
| QTD_ENT | NUMBER [INFERÊNCIA] | | Quantidade efetivamente entregue/entrada | Código |
| QTD_DEV | NUMBER [INFERÊNCIA] | | Quantidade devolvida ao fornecedor | Código |
| QTD_FALTA | NUMBER [INFERÊNCIA] | | Quantidade em falta (divergência fatura x entrega) | Código |
| QTD_AVARIA | NUMBER [INFERÊNCIA] | | Quantidade recebida com avaria | Código |
| MOTIVO | VARCHAR2 [INFERÊNCIA] | | Motivo da devolução | Código |
| TIPO_DEV | CHAR [INFERÊNCIA] | | Tipo de devolução | Código |
| DATA_DEV | DATE [INFERÊNCIA] | | Data da devolução | Código |
| NF_DEVOL | NUMBER(6) [INFERÊNCIA] | | Número da NF de devolução emitida (= `FRSAID.SNUMDOC`) | Código (`gan_2.prg:15551`) |
| SERIE | CHAR(2) [INFERÊNCIA] | | Série da NF de devolução (= `FRSAID.SSERIE`) | Código |
| TIPO_NFDEV | CHAR(2) [INFERÊNCIA] | | Tipo de documento da NF de devolução (= `FRSAID.STIPDOC`) | Código |

### Relacionamentos
- Alimentada por cópia campo a campo de uma tabela intermediária `PDEVFOR` (pedido de devolução) — ver `gan_2.prg:15528-15558`.
- `NF_DEVOL + SERIE + TIPO_NFDEV` → `FRSAID.SNUMDOC + SSERIE + STIPDOC` — NF de devolução emitida contra o fornecedor.
- `FORNECEDOR` → `SCADGER`/cadastro de fornecedores.
- Relacionada a `ERENT`/`ERECOMP` (entrada original de compra) via lógica em `ext_ent_sai.prg`, `ext_ent_sai_2.prg`,
  `extr_nf_es_filiais.prg` (chave `TFOR + TDOCEXT + RECOD`).

### Rotinas .prg relevantes
- `gan_2.prg` — bloco "Transfere dados para a tabela fdevfor" (linha ~15528): gera relatório T1 de devolução ao fornecedor a partir de
  `PDEVFOR`, após emissão da NF de devolução.
- `ext_ent_sai.prg` / `ext_ent_sai_2.prg` — extração de entradas/saídas, consulta `FDEVFOR` vinculando fornecedor+documento+produto
  (comentário do código cita migração para Oracle: "RFS36907 SP12 - Migracao Oracle (fdevfor)").
- `csc_fiscal_sxef.prg` — validação fiscal usa `FDEVFOR`.
- `extracao_robo.prg`, `rel_valida_vendas.prg`, `extr_nf_es_filiais.prg` — extrações/robôs de relatório.
- `gan_1.prg` — 47 referências, provavelmente telas de consulta/emissão.

### Observações / Inferências assumidas
- **Nenhum campo desta tabela pôde ser confirmado por DDL** (não consta no arquivo consolidado); todos os tipos são estimativas por
  nome/uso. A variável de controle `lFdevforOracle := IsTableOracle("FDEVFOR")` encontrada em vários arquivos indica que esta tabela
  passou por uma migração DBF → Oracle registrada como "RFS36907 SP12", com mudança de tamanho de chave de documento externo de 6 para
  9 dígitos — sinal de que o layout pode ter mudado entre versões.
- Diferente das demais tabelas do domínio, `FDEVFOR` parece ser **exclusivamente de saída/relatório (append-only)**: não foram
  encontradas rotinas de `Rec_Lock`/`Replace` alterando registros existentes, apenas `DbAppend` (em `gan_2.prg`) e consultas (`DbSeek`)
  em outros programas.

---

## FRSERV_C
**Propósito de negócio:** Tabela de **classificação contábil de serviços** — associa cada serviço vendido (`FRSERV`, identificado por
`CHAVESERV` + `TIPOSERV`) a um grupo de agrupamento contábil (`CODGRUPO`), usado pelas rotinas de contabilização (`contabsrv.prg`,
`libcontabil.prg`) para decidir a conta contábil de destino do lançamento do serviço.
**Prefixo de campos:** nenhum prefixo fixo.
**Chave de consulta / índice principal:** Order 2: `CHAVESERV(7 ou 9) + TIPOSERV` (`api-fastprime.prg:1364-1365`,
`api-fastsignature.prg:1180-1181`, `atualizabasectb.prg:103-104`) — o comprimento de `CHAVESERV` foi ampliado de 7 para 9 dígitos
(comentário "PPM1141 - Harold - 06-04-2023", migração de capacidade do certificado de serviço).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CHAVESERV | NUMBER(9) (antes NUMBER(7)) | NOT NULL | Chave do certificado de serviço (FK `FRSERV.GCERT`/`GCHAVESERV`) | Código |
| TIPOSERV | CHAR(2) | | Tipo/série do serviço (ex. `PX`, `PF`, `3X`) | Código (`api-fastprime.prg:1365`) |
| CODGRUPO | NUMBER(7 ou 9) | | Código do grupo de agrupamento contábil | Código (`ganlib3.prg:58465-58496`) |
| FLAGCTB | CHAR(1) [INFERÊNCIA] | | Flag de contabilização/status contábil, usado para ordenar por prioridade (`libcontabil.prg:6507-6590`) | Código |

### Relacionamentos
- `CHAVESERV + TIPOSERV` → `FRSERV.GCERT/GCHAVESERV + GSERV` — serviço vendido classificado.
- `CODGRUPO` → tabela de grupos contábeis (não investigada neste domínio).

### Rotinas .prg relevantes
- `contabsrv.prg` — "programa para contabilizar os serviços lançados no caixa"; roda em rotina noturna, consulta `CODGRUPO, TIPOSERV`
  de `FRSERV_C` para classificar o lançamento contábil de cada serviço.
- `libcontabil.prg` — usa `FLAGCTB` de `FRSERV_C` para ordenação/priorização de contabilização (linhas 6507-6590).
- `cor_gruposerv.prg` — tela de verificação/geração de chave de agrupamento de serviço (lógica majoritariamente comentada/legada no
  código atual).
- `atualizabasectb.prg` — alimenta base MASTERSAF com movimentos contábeis, consulta `FRSERV_C`.
- `bi_ajusta_fnfcontr.prg`, `bi_carga_lancamentos.prg`, `bi_exporta_servicos.prg`, `bi_importa_servicos.prg` — módulo de Contabilidade
  Gerencial (BI), todos abrem `FRSERV_C` como parte do fluxo de conciliação de lançamentos de serviço.

### Observações / Inferências assumidas
- Apenas 4 campos foram identificados via `frserv_c->campo`; consultas SQL diretas (`SELECT codgrupo, tiposerv FROM frserv_c`)
  confirmam pelo menos essas duas colunas como as efetivamente usadas na maior parte do código. É provável que a tabela física tenha
  mais colunas (ex. datas de criação/alteração) não referenciadas nas rotinas grepadas.

---

## FRSERV_TMP
**Propósito de negócio:** Estrutura-espelho/staging da tabela mestre de serviços vendidos **`FRSERV`** (garantias estendidas, seguros,
suporte digital, instalação, NIO, FastPrime etc.), usada nas rotinas de caixa/faturamento (`caixa_lib.prg`, `caixa_at.prg`) e nas APIs de
integração (`api-fastprime.prg`, `api-fastsignature.prg`, `api-billing-invoice.prg`) como área de trabalho intermediária para localizar,
validar e eventualmente gravar/atualizar registros de serviço antes (ou em paralelo) da gravação definitiva em `FRSERV`. É, de longe, a
tabela mais referenciada do domínio (300+ ocorrências em `caixa_lib.prg` isoladamente).
**Prefixo de campos:** `G` (idêntico ao de `FRSERV`)
**Chave de consulta / índice principal:**
- Order 1: `GEMP(1) + GFIL(2) + GSERV(1) + GNF(6) + GCLI(7)` [INFERÊNCIA de composição, ver `ganlib3.prg:68205`:
  `dbseek( str(pcodEmp,1) + pcodFil + cServ + STR(pnumdoc,6) + pcodCli )`].
- Order 2: `GCERT(9, antes 7)` — busca por certificado do serviço (`api-billing-invoice.prg:520`).
- Order 3: usado em `acc_dav_pend_cx.prg:277` (`TB("FRSERV_TMP"); FRSERV_TMP->(dbSetOrder(3))`), chave não confirmada.
- Order 4: `GPED(7 [+ "K"])` — busca por pedido (`api-billing-invoice.prg:574-575`, comentário "IN87001091").

### Campos
Lista completa de campos identificados via grep `frserv_tmp->campo` (idêntica, por padrão de nomenclatura `G*`, à estrutura de
`FRSERV` descrita no consolidado — ver seção "Observações"):

| Campo | Tipo (inferido) | Descrição | Fonte |
|---|---|---|---|
| GCERT | NUMBER(9, antes 7) | Número do certificado do serviço (PK lógica) | Consolidado + Código |
| GEMP | NUMBER(1) | Empresa | Consolidado |
| GFIL | CHAR(2) | Filial de venda | Consolidado |
| GFIL_NFSRV | CHAR(2) | Filial de emissão da NFSe | Consolidado |
| GCODS | CHAR(2) | Código do tipo de serviço | Consolidado |
| GSERV | CHAR(1) | Tipo de serviço: `Y`=Suporte Digital, `X`=FastPrime, `N`=NIO, `S`=Seguro, `G`=Garantia, `H`=Habilitação, `M`=Market Place, `I`=Instalação, `K`=(ver observação) | Consolidado |
| GVRSERV | NUMBER(13,2) | Valor do serviço | Consolidado |
| GDTVENGAR | DATE | Data de vencimento da garantia | Consolidado |
| GHRVENGAR | [INFERÊNCIA] | Hora de vencimento da garantia | Código |
| GDTGARIN / GDTGAREND | DATE [INFERÊNCIA] | Data início/fim da garantia | Código |
| GDTSEGIN / GDTSEGEND | DATE [INFERÊNCIA] | Data início/fim do seguro | Código |
| GDTPGIN / GDTPGEND | DATE [INFERÊNCIA] | Data início/fim de pagamento (parcelamento do serviço) | Código |
| GNIOAGENDA | LOGICAL(1) | Indica se é NIO agendado | Consolidado |
| GIDAGENDA | NUMBER [INFERÊNCIA] | Identificador do agendamento (FK `FAGINST.AGEI`) | Código (`caixa_lib.prg:15353,19284,19360`) |
| GTAB | CHAR(2) | Tabela de preço | Consolidado |
| GTABVND | [INFERÊNCIA] | Tabela de venda | Código |
| GCLI | CHAR(6 ou 7) | Cliente | Consolidado |
| GCLINFSERV | [INFERÊNCIA] | Cliente para NFSe | Código |
| GNF | NUMBER(6) | Número da NF de venda do serviço | Código (`caixa_lib.prg:26922,27412`: `Str(frserv->gnf,6)`) |
| GSERIE | CHAR(2) | Série da NF | Código |
| GPED | NUMBER(7) | Pedido | Código |
| GPEDSITE | [INFERÊNCIA] | Pedido de origem site | Código |
| GVEND | CHAR(7) [INFERÊNCIA] | Vendedor | Código |
| GTURNO | [INFERÊNCIA] | Turno de venda | Código |
| GTIPOVDA | [INFERÊNCIA] | Tipo de venda | Código |
| GCODP / GCODORIG / GCODLST | [INFERÊNCIA] | Código do produto / origem / lista | Código |
| GCOMISR / GCOMISV | NUMBER [INFERÊNCIA] | Comissão (representante/vendedor) | Código |
| GCOND | [INFERÊNCIA] | Condição | Código |
| GCONF_BO | [INFERÊNCIA] | Confirmação Back Order | Código |
| GDESPFIN | NUMBER [INFERÊNCIA] | Despesa financeira | Código |
| GENC_CP | [INFERÊNCIA] | Encargo (contas a pagar?) | Código |
| GFLAGCNT | [INFERÊNCIA] | Flag de contrato | Código |
| GEMBUT_CUP | [INFERÊNCIA] | Valor "embutido" no cupom | Código |
| GLANCCX | [INFERÊNCIA] | Lançamento de caixa vinculado | Código |
| GCANCDIF | [INFERÊNCIA] | Cancelamento diferido | Código |
| GCHAVECANC | [INFERÊNCIA] | Chave de cancelamento | Código |
| GCHAVECX | [INFERÊNCIA] | Chave de caixa | Código |
| GCHAVELOJA | [INFERÊNCIA] | Chave da loja | Código |
| GCHAVEORIG | [INFERÊNCIA] | Chave original (troca/reemissão) | Código |
| GCHAVESERV | NUMBER(9, antes 7) | Chave do serviço (mesmo domínio de `GCERT`/`FRSERV_C.CHAVESERV`) | Consolidado |
| GNSERIE | [INFERÊNCIA] | Número de série do produto vinculado ao serviço | Código |
| GNUMCAMP | NUMBER(6) [INFERÊNCIA, por analogia a `ESERVCORT.ECOD_CAMPA`] | Número da campanha (cortesia/promoção) | Código |
| GNUMCEL / GINFCEL | [INFERÊNCIA] | Número de celular / informação de celular (contato do cliente) | Código |
| GINFEMAIL / GEMAILCLI | [INFERÊNCIA] | Informação de e-mail / e-mail do cliente | Código |
| GGCIDRES | [INFERÊNCIA] | Cidade de residência do cliente | Código |
| GPARC | [INFERÊNCIA] | Parcela | Código |
| GPERCORR | [INFERÊNCIA] | Percentual de correção | Código |
| GPERPROLAB / GVALPROLAB | [INFERÊNCIA] | Percentual/valor de pró-labore | Código |
| GPLN_PRIME | [INFERÊNCIA] | Plano FastPrime | Código |
| GPRIMEREC | [INFERÊNCIA] | Registro FastPrime | Código |
| GREC | [INFERÊNCIA] | Registro | Código |
| GREP | [INFERÊNCIA] | Representante | Código |
| GSEQ / GSEQGERAL | [INFERÊNCIA] | Sequência (item/geral) | Código |
| GSTATUS | CHAR(1) [INFERÊNCIA] | Status do serviço (usado em validação `Empty(frserv->gstatus)` — vazio = ativo) | Código (`ganlib3.prg:68206`) |
| GTITPG | [INFERÊNCIA] | Título de pagamento | Código |
| GVALCORR | NUMBER [INFERÊNCIA] | Valor de correção | Código |
| GVALREF | NUMBER [INFERÊNCIA] | Valor de referência | Código |
| GVRCANCLI | NUMBER [INFERÊNCIA] | Valor de cancelamento pelo cliente | Código |
| GVRCOFINS / GVRICM / GVRIOF / GVRIPI / GVRISS / GVRPIS / GVRSJUR / GVRENCARG | NUMBER [INFERÊNCIA] | Valores de tributos/encargos incidentes sobre o serviço | Código |
| GVRPROD | NUMBER [INFERÊNCIA] | Valor do produto vinculado | Código |
| GBASECOM / GBASECM1 | NUMBER [INFERÊNCIA] | Base de comissão | Código |
| GBCICM | NUMBER [INFERÊNCIA] | Base de cálculo ICMS | Código |
| GAXBENEF | [INFERÊNCIA] | Benefício auxiliar | Código |
| GDTBCOM | DATE [INFERÊNCIA] | Data base de comissão | Código |
| GDTAGENDA | DATE [INFERÊNCIA] | Data do agendamento | Código |
| GDTTCANC | DATE [INFERÊNCIA] | Data/hora de cancelamento | Código |
| GDTTFAT | DATE [INFERÊNCIA] | Data/hora de faturamento | Código |
| GDTTPG | DATE [INFERÊNCIA] | Data/hora de pagamento | Código |
| GHRCOM | [INFERÊNCIA] | Hora da comissão | Código |
| GIDAGENDA | ver acima | | |
| GNOM | VARCHAR2 [INFERÊNCIA] | Nome do cliente (provável junção com cadastro) | Código |

### Relacionamentos
- `GCERT`/`GCHAVESERV` → `FRSERV_C.CHAVESERV` — classificação contábil do serviço.
- `GIDAGENDA` → `FAGINST.AGEI` — agenda de instalação vinculada (quando `GSERV` indica instalação/NIO/suporte digital).
- `GEMP + GFIL + GNF + GSERIE` → `FRSAID` — NF de venda onde o serviço foi vendido.
- `GCLI` → `SCADGER.RCOD`.
- `GCODP` → `ESERVCORT_CP.ECOD_PROD` / `SUPDIGCORT.CODPROD` — vínculo com campanhas de cortesia de serviço.
- `GCODS` → `ESERVCORT->(dbseek(frserv_tmp->gcods))` — tipo de serviço usado para localizar campanha de cortesia ativa
  (`api-order-srv.prg:752`).

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — núcleo do fechamento de caixa; grava, consulta e valida `FRSERV_TMP` extensivamente (348
  ocorrências cada).
- `loja.prg` — tela de venda em loja, grava serviços vendidos.
- `ganlib2.prg`, `ganlib4.prg` — funções auxiliares de geração de NFSe/serviço.
- `api-fastprime.prg`, `api-fastsignature.prg`, `api-fmso2.prg`, `api-billing-invoice.prg`, `api-expedition.prg` — integrações via API
  que consultam/atualizam `FRSERV_TMP`.
- `caixa_at.prg`, `caixa_old.prg`, `caixa_ecf.prg` — variações de fechamento de caixa (ECF, atendimento).
- `acc_dav_pend_cx.prg` — pendências de DAV (documento auxiliar de venda) no caixa.

### Observações / Inferências assumidas
- O nome `FRSERV_TMP` sugere uma tabela temporária/staging, mas o código a abre exclusivamente com `tb("frserv_tmp")` (abertura de
  tabela real Oracle) — **não é uma tabela `DbCreate` local**. Foi mantida a marcação de "staging" apenas como caracterização de uso
  (espelho operacional de `FRSERV`), não como "[TABELA TEMPORÁRIA]" no sentido pedido pela metodologia (que se refere a
  `DbCreate` local).
- A estrutura de campos foi obtida por dois métodos combinados: (1) grep direto `frserv_tmp->campo` no código atual; (2) analogia com a
  estrutura de `FRSERV` documentada no consolidado (mesmo prefixo `G`, mesmos nomes de campo onde há sobreposição: `GCERT`, `GEMP`,
  `GFIL`, `GFIL_NFSRV`, `GCODS`, `GSERV`, `GVRSERV`, `GDTVENGAR`, `GNIOAGENDA`, `GTAB`, `GCLI`). A imensa maioria dos campos
  adicionais (tributos, comissão, agenda) não tem tipo/precisão confirmável apenas pelo grep e está marcada `[INFERÊNCIA]`.
- `GSERV = "K"` foi visto em comentários (`api-fmso2.prg:1067`, `//"3X"`) mas seu significado exato não foi confirmado — possivelmente
  um tipo de serviço específico do fluxo FMSO2 (integração de garantia estendida por seguradora).

---

## FAGINST
**Propósito de negócio:** **Agenda de Instalação/Serviço** — controla o agendamento de visitas técnicas (instalação, NIO, suporte
técnico) vinculadas a um serviço vendido (`FRSERV`/`FRSERV_TMP`), incluindo endereço de atendimento, boleto/cobrança, data/hora e
duração prevista, e o status de execução (`AGMBGERADO`/`AGMBTIPO`).
**Prefixo de campos:** `AG`
**Chave de consulta / índice principal:**
- Order 1: `AGEI` — chave do evento/agendamento (`caixa_lib.prg:15351-15353,19284,19360`), casa com `FRSERV(_TMP).GIDAGENDA`.
- Order 2: `AGEMP(1) + AGFIL(2) + AGNF(6) + AGSERIE(2)` — busca pela NF (`caixa_lib.prg:26432,26497,26922,27412`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| AGEI | [INFERÊNCIA, chave] | NOT NULL | Identificador do agendamento (equivale a `FRSERV.GIDAGENDA`) | Código |
| AGEMP | NUMBER(1) | | Empresa | Código |
| AGFIL | CHAR(2) | | Filial | Código |
| AGNF | NUMBER(6) | | Número da NF vinculada ao serviço | Código |
| AGSERIE | CHAR(2) | | Série da NF | Código |
| AGCLI | CHAR(7) [INFERÊNCIA] | | Cliente | Código |
| AGCODINST | [INFERÊNCIA] | | Código do instalador/técnico | Código |
| AGDATA | DATE | | Data do agendamento | Código |
| AGDTINC | DATE [INFERÊNCIA] | | Data de inclusão do registro | Código |
| AGHRINC | [INFERÊNCIA] | | Hora de inclusão | Código |
| AGHRINICIO | [INFERÊNCIA] | | Hora de início da instalação | Código |
| AGDURACAO | [INFERÊNCIA] | | Duração prevista da visita | Código |
| AGPER | [INFERÊNCIA] | | Período (manhã/tarde) | Código |
| AGSEQ | NUMBER(2) | | Sequência (visto em `Str(...,2)`) | Código (`gan_23f.prg:35638,35661`, `ganlib1.prg`) |
| AGTIPO | [INFERÊNCIA] | | Tipo de agendamento/serviço | Código |
| AGTABELA | [INFERÊNCIA] | | Tabela de preço | Código |
| AGPEDIDO | NUMBER(7) [INFERÊNCIA] | | Pedido vinculado | Código |
| AGOS | [INFERÊNCIA] | | Ordem de Serviço | Código |
| AGLINHA | [INFERÊNCIA] | | Linha de produto | Código |
| AGEND1 / AGEND2 / AGEND3 | VARCHAR2 [INFERÊNCIA] | | Linhas de endereço do local de instalação | Código |
| AGBOLETO | [INFERÊNCIA] | | Número/indicador de boleto de cobrança da instalação | Código |
| AGMAILINS / AGMAILSUP | LOGICAL [INFERÊNCIA] | | Indicadores de e-mail enviado (instalador/supervisor) | Código |
| AGMBGERADO | LOGICAL/CHAR [INFERÊNCIA] | | Indica se a mensagem/OS foi gerada para o parceiro de instalação | Código |
| AGMBTIPO | [INFERÊNCIA] | | Tipo de geração (parceiro de instalação) | Código |
| AGNFEMIT | LOGICAL [INFERÊNCIA] | | Indica se a NF de instalação já foi emitida | Código |
| AGLANCCX | [INFERÊNCIA] | | Lançamento de caixa vinculado | Código |
| AGUSER | CHAR(10) [INFERÊNCIA] | | Usuário que agendou | Código |
| AGUSINST | [INFERÊNCIA] | | Usuário/instalador responsável pela execução | Código |
| AGINSTDIF | [INFERÊNCIA] | | Indicador de instalação em local diferente | Código |

### Relacionamentos
- `AGEI` → `FRSERV.GIDAGENDA` / `FRSERV_TMP.GIDAGENDA` — serviço de instalação que originou o agendamento (N:1 ou 1:1).
- `AGEMP + AGFIL + AGNF + AGSERIE` → `FRSAID.SEMP + SFIL + SNUMDOC + SSERIE` — NF de venda do serviço/produto instalado.
- `AGCLI` → `SCADGER.RCOD`.
- Consultada/gravada em conjunto com `FAGLOG` (histórico de eventos do mesmo agendamento) via `SaveStatusAlias({"faglog","faginst",...})`
  (`ganlib1.prg:33949`).

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — maior concentração de uso (242 ocorrências cada); agenda a instalação no momento da venda do
  serviço e localiza/atualiza o registro ao processar NF/OS.
- `ganlib1.prg` — 267 ocorrências; lógica de geração/consulta de agenda em múltiplos fluxos.
- `gan_23f.prg` — módulo de faturamento/venda loja consulta `FAGINST` (176 ocorrências).
- `ganlib4.prg` — geração de NFSe consulta agenda de instalação (153 ocorrências).

### Observações / Inferências assumidas
- Nenhuma seção do consolidado documenta `FAGINST`; toda a estrutura acima foi obtida exclusivamente por grep de campo e leitura de
  trechos de código (`caixa_lib.prg`). A maioria dos tipos/tamanhos está marcada `[INFERÊNCIA]`.

---

## FAGLOG
**Propósito de negócio:** **Log de eventos/histórico de alterações** da agenda de instalação (`FAGINST`) — tabela append-only (somente
`DbAppend`, sem `DbSeek`/`DbSetOrder` direto no código analisado) que registra cada mudança de data/filial/empresa de um agendamento,
para fins de auditoria e consulta de histórico ao cliente.
**Prefixo de campos:** `AG`
**Chave de consulta / índice principal:** Nenhum `DbSetOrder`/`DbSeek` local encontrado — o acesso observado é **sempre via SQL**
(`Query(cSql, {...}, ..., "FAGLOG", 2)`), filtrando por `AGEMP + AGCLI` ou por `AGEMP + AGFIL + AGNF + AGSERIE`, ordenado por
`AGDATAEV, AGHORAEV` (`ganlib3.prg:66644-66658`). Gravação via `FAGLOG->(DbAppend())` (`ganlib3.prg:66866`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| AGEMP | NUMBER(1) | | Empresa (valor atual) | Código |
| AGFIL | CHAR(2) | | Filial (valor atual) | Código |
| AGNF | NUMBER(6) | | NF (valor atual) | Código |
| AGSERIE | CHAR(2) | | Série (valor atual) | Código |
| AGCLI | CHAR(7) | | Cliente | Código |
| AGDATA | DATE | | Data do agendamento (valor atual/novo) | Código |
| AGPER | [INFERÊNCIA] | | Período (valor atual/novo) | Código |
| AGEMPANT | NUMBER(1) [INFERÊNCIA] | | Empresa anterior (antes da alteração) | Código |
| AGFILANT | CHAR(2) [INFERÊNCIA] | | Filial anterior | Código |
| AGNFANT | NUMBER(6) [INFERÊNCIA] | | NF anterior | Código |
| AGSERIEANT | CHAR(2) [INFERÊNCIA] | | Série anterior | Código |
| AGPERANT | [INFERÊNCIA] | | Período anterior | Código |
| AGDATAANT | DATE [INFERÊNCIA] | | Data anterior | Código |
| AGDATAEV | DATE | | Data do evento de log (usada para ordenação) | Código |
| AGHORAEV | [INFERÊNCIA] | | Hora do evento de log | Código |
| AGEVENTO | VARCHAR2 [INFERÊNCIA] | | Descrição/tipo do evento registrado | Código |
| AGUSEREV | CHAR(10) [INFERÊNCIA] | | Usuário que gerou o evento | Código |

### Relacionamentos
- `AGEMP + AGFIL + AGNF + AGSERIE` → `FAGINST` (mesma chave lógica) — histórico de alterações do agendamento correspondente.
- `AGCLI` → `SCADGER.RCOD`.

### Rotinas .prg relevantes
- `ganlib3.prg` (e variantes `ganlib3_new.prg`, `ganlib3_old.prg`, `ganlib3_old_090926.prg` — cópias históricas do mesmo arquivo) —
  única fonte de leitura/gravação encontrada: função em torno da linha 66637-66924 consulta histórico por cliente ou por NF (via SQL
  direto `SELECT * FROM FAGLOG WHERE ...`) e grava novo evento com `FAGLOG->(DbAppend())`; comentário do código: "grava registro no
  FAGLOG" / "faglog deve estar posicionado".

### Observações / Inferências assumidas
- Tabela de **auditoria/log**, não participa de regras de negócio transacionais — apenas registra "de-para" de mudanças de
  data/filial/NF de um agendamento de `FAGINST`. Muitos campos `*ANT` (valor anterior) foram inferidos por simetria com os campos atuais
  (`AGEMP`↔`AGEMPANT`, etc.), já que o grep só retornou os nomes, sem contexto de atribuição detalhado.

---

## ESERVCORT
**Propósito de negócio:** Cabeçalho de **campanhas de serviço de cortesia** (ex.: Suporte Digital gratuito por N unidades ou por
período, financiado por fabricante) — define o tipo de controle da campanha (por quantidade ou por data), período de vigência, status
de aprovação/encerramento e valor de custo a ser debitado do fabricante.
**Prefixo de campos:** `E`
**Chave de consulta / índice principal:**
- Order 1: `ECOD_CAMPA(6)` — busca pela campanha (`gan_23f.prg:62838,63411,63445,63472,63637`, `ganlib3.prg:1718,2508`).
- Order 2: `ECOD_CORT` [INFERÊNCIA de composição] — busca por código do serviço de cortesia (`gan_23f.prg:62637`,
  `api-order-srv.prg:752`: `eservcort->(dbsetorder(2),dbseek(frserv_tmp->gcods))`).
- Order 3: usado em `gan_467.prg:37075` (`dbseek(str(jndeb->jnumero,6))`) — provável índice por número de nota de débito
  (`ENOTADEB`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ECOD_CAMPA | NUMBER(6) | NOT NULL | Código da campanha de cortesia | Código |
| ECOD_CORT | [INFERÊNCIA] | | Código do serviço de cortesia (relacionado a `FRSERV_TMP.GCODS`) | Código |
| ETIPO | CHAR(1) | | Tipo de controle da campanha: `Q`=por Quantidade, `D`=por Data (ver domínio abaixo) | Código |
| EDATA_INI | DATE | | Data de início de vigência (usada quando `ETIPO="D"`) | Código |
| EDATA_FIM | DATE [INFERÊNCIA] | | Data de fim de vigência prevista | Código |
| EDATA_ENC | DATE | | Data de encerramento efetivo da campanha | Código |
| EDATA_APRO | DATE | | Data de aprovação (ativação) da campanha | Código |
| EDATA_REF | DATE [INFERÊNCIA] | | Data de referência | Código |
| EHORA_ENC | [INFERÊNCIA] | | Hora de encerramento | Código |
| EHORA_APRO | [INFERÊNCIA] | | Hora de aprovação | Código |
| EHORA_REF | [INFERÊNCIA] | | Hora de referência | Código |
| ESTATUS | CHAR(1) | | Status da campanha: `A`=Ativa, `I`=Inativa (ver domínio abaixo) | Código |
| EUSER | CHAR(10) [INFERÊNCIA] | | Usuário que criou a campanha | Código |
| EUSER_APRO | CHAR(10) [INFERÊNCIA] | | Usuário que aprovou | Código |
| EUSER_ENC | CHAR(10) | | Usuário que encerrou | Código (`gan_23f.prg:62721`) |
| EVALOR | NUMBER [INFERÊNCIA] | | Valor da cortesia (venda) | Código |
| EVALOR_CUS | NUMBER [INFERÊNCIA] | | Valor de custo da cortesia (a ser debitado do fabricante) | Código (`gan_23f.prg:62646,62766`) |
| ENOTADEB | NUMBER(6) | | Número da nota de débito emitida contra o fabricante para ressarcimento do custo | Código (`gan_23f.prg:63367-63369`) |
| SR_RECNO | NUMBER(15) [INFERÊNCIA] | | RecNo Oracle | Código (`gan_23f.prg`, campo citado em query) |

**Domínio ETIPO** — fonte: `ganlib3.prg:1522-1591,2104-2109,2509,68246-68254`
| Valor | Significado |
|---|---|
| `Q` | Campanha controlada por **Quantidade** (consome saldo em `ESERVCORT_CP.ESALDO`) |
| `D` | Campanha controlada por **Data** (válida entre `EDATA_INI`/`EDATA_APRO` e `EDATA_ENC`) |
| `A` | Visto em `ganlib3.prg:2509` (`etipo=="Q" .or. etipo=="A"`) — variante adicional não plenamente caracterizada |

**Domínio ESTATUS**
| Valor | Significado |
|---|---|
| `A` | Ativa |
| `I` | Inativa |

### Relacionamentos
- `ECOD_CAMPA` → `ESERVCORT_CP.ECOD_CAMPA` — produtos elegíveis para a campanha (1:N).
- `ECOD_CAMPA` → `SUPDIGCORT.CODCAMPA` — registros de utilização da cortesia por cliente/NF (1:N).
- `ECOD_CORT` → `FRSERV_TMP.GCODS` — tipo de serviço de cortesia vendido.
- `ENOTADEB` → nota de débito contra fabricante (contas a pagar/receber, fora do escopo deste domínio).

### Rotinas .prg relevantes
- `gan_23f.prg` — tela de cadastro/aprovação/encerramento de campanhas de cortesia (funções em torno das linhas 62450-63700):
  aprovação (`EDATA_APRO`/`EUSER_APRO`), encerramento (`EDATA_ENC`/`EUSER_ENC`), emissão de nota de débito (`ENOTADEB`).
- `ganlib3.prg` — lógica central de verificação de elegibilidade de produto/campanha (`GrvSupDigCort`, linhas ~1500-2650 e
  ~68160-68400): decide se um produto devolvido/trocado tem direito à cortesia com base em `ETIPO` (Q/D) e datas/saldo.
- `internet.prg` — integração com site consulta campanhas de cortesia.
- `api-order-srv.prg` — API de pedidos consulta campanha ativa por tipo de serviço (`GCODS`).
- `gan_467.prg` — vínculo com nota de débito (`JNDEB->JNUMERO`).

### Observações / Inferências assumidas
- A rotina `GrvSupDigCort()` (ver `SUPDIGCORT` abaixo) contém a query SQL mais completa observada sobre `ESERVCORT`, confirmando os
  campos `ETIPO`, `EDATA_ENC`, `EDATA_APRO`, `EDATA_INI` como os efetivamente usados na regra de elegibilidade.

---

## ESERVCORT_CP
**Propósito de negócio:** Itens (produtos) elegíveis de cada campanha de serviço de cortesia (`ESERVCORT`), com controle de saldo
disponível quando a campanha é do tipo "por Quantidade" (`ETIPO="Q"`).
**Prefixo de campos:** `E`
**Chave de consulta / índice principal:**
- Order 1: uso genérico (`gan_23f.prg:62941`, sem chave de seek explícita no trecho grepado).
- Order 2: `ECOD_PROD` — busca por produto elegível (`ganlib3.prg:1562-1563,1697-1698,2081-2082,68241`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ECOD_CAMPA | NUMBER(6) | NOT NULL | Campanha (FK `ESERVCORT.ECOD_CAMPA`) | Código |
| ECOD_PROD | CHAR(14) [INFERÊNCIA, por analogia a demais códigos de produto do domínio] | | Produto elegível para a cortesia | Código |
| EQUANT | NUMBER [INFERÊNCIA] | | Quantidade total concedida à campanha para este produto | Código |
| ESALDO | NUMBER [INFERÊNCIA] | | Saldo ainda disponível (decrementado a cada utilização) | Código |

### Relacionamentos
- `ECOD_CAMPA` → `ESERVCORT.ECOD_CAMPA` (N:1).
- `ECOD_PROD` → `ECADMAT` (cadastro de produto) / `FRSERV_TMP.GCODP` (produto vinculado ao serviço vendido).
- Consultada em `SUPDIGCORT` (via `GrvSupDigCort`) para decidir se um produto trocado ainda tem saldo de cortesia disponível
  (`ganlib3.prg:68210-68259`, JOIN SQL `eservcort_cp LEFT JOIN eservcort ... LEFT JOIN eservcort_tb`).

### Rotinas .prg relevantes
- `ganlib3.prg` — cadastro/consulta de produtos elegíveis por campanha (funções em torno de 1500-2650); também usada na regra de
  elegibilidade de `GrvSupDigCort()`.
- `gan_23f.prg` — tela de cadastro de campanha inclui manutenção de `ESERVCORT_CP`.
- `internet.prg` — 54 ocorrências, provável exportação/consulta de elegibilidade para o site.

### Observações / Inferências assumidas
- Existe uma terceira tabela relacionada, **`ESERVCORT_TB`** (tabela de preço elegível por campanha — `ECOD_CAMPA + <tabela>`), citada
  em `ganlib3.prg:68183-68225,68245`, mas **fora do escopo das tabelas solicitadas neste domínio**; mencionada aqui apenas como
  relacionamento adicional relevante para quem for reescrever a regra completa de elegibilidade.

---

## SUPDIGCORT
**Propósito de negócio:** Tabela de **controle de utilização da cortesia de Suporte Digital** por cliente/produto/NF — evita que a
mesma cortesia seja concedida mais de uma vez para o mesmo produto ao longo de sucessivas trocas. Guarda até **3 "slots" de NF**
(NF de venda original, 1ª troca, 2ª troca), cada um com empresa/filial/tabela/número/série/cliente próprios.
**Prefixo de campos:** nenhum prefixo fixo (nomes diretos: `CODEMP1..3`, `CODFIL1..3`, etc.).
**Chave de consulta / índice principal:**
- Order 1: `CODEMP1(1) + CODFIL1(2) + NUMNF1(6) + SERINF1(2)` — chave da NF original (`ganlib3.prg:68272`, comentário explícito:
  `// FTROCAS->REMP + FTROCAS->RFIL + FTROCAS->RNFORI + FTROCAS->RSERIE`).
- Order 2: `CODPROD + CODSERV [+ CODCERT]` — busca por produto (`caixa_lib.prg:12765-13266`, campos comentados no código:
  `AllTrim(supdigcort->codprod)+AllTrim(SUPDIGCORT->CODSERV)`).
- Order 3: `CODEMP1(1) + CODFIL1(2) + NUMNF1(6) + SERINF1(2)` (mesma composição do order 1, usada em `ganlib3.prg:68197`, possivelmente
  índice alternativo/duplicado ou variante de filtro).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CODEMP1 | NUMBER(1) | NOT NULL | Empresa da NF de venda original | Código |
| CODFIL1 | CHAR(2) | NOT NULL | Filial da NF de venda original | Código |
| CODTAB1 | CHAR(2) | | Tabela da NF de venda original | Código |
| NUMNF1 | NUMBER(6) | NOT NULL | Número da NF de venda original | Código |
| SERINF1 | CHAR(2) | NOT NULL | Série da NF de venda original | Código |
| CODCLI1 | CHAR(7) | | Cliente na NF de venda original | Código |
| CODEMP2 | NUMBER(1) | | Empresa da 1ª NF de troca | Código |
| CODFIL2 | CHAR(2) | | Filial da 1ª NF de troca | Código |
| CODTAB2 | CHAR(2) | | Tabela da 1ª NF de troca | Código |
| NUMNF2 | NUMBER(6) | | Número da 1ª NF de troca (gravado via `sTrunca6Dig()`) | Código |
| SERINF2 | CHAR(2) | | Série da 1ª NF de troca | Código |
| CODCLI2 | CHAR(7) | | Cliente na 1ª NF de troca | Código |
| CODEMP3 | NUMBER(1) | | Empresa da 2ª NF de troca | Código |
| CODFIL3 | CHAR(2) | | Filial da 2ª NF de troca | Código |
| CODTAB3 | CHAR(2) [INFERÊNCIA, por simetria] | | Tabela da 2ª NF de troca | Código |
| NUMNF3 | NUMBER(6) | | Número da 2ª NF de troca | Código |
| SERINF3 | CHAR(2) | | Série da 2ª NF de troca | Código |
| CODPROD | CHAR(14) [INFERÊNCIA] | | Código do produto com direito à cortesia | Código |
| CODSERV | CHAR(1 ou 2) [INFERÊNCIA] | | Tipo de serviço de cortesia (ex. `Y`=Suporte Digital) | Código |
| CODCERT | NUMBER(7 ou 9) [INFERÊNCIA] | | Certificado do serviço (FK `FRSERV_TMP.GCERT`) | Código |
| CODCAMPA | NUMBER(6) | | Campanha de cortesia associada (FK `ESERVCORT.ECOD_CAMPA`) | Código |
| UTILIZA | LOGICAL/NUMBER [INFERÊNCIA] | | Indicador de utilização da cortesia | Código |

### Relacionamentos
- `CODEMP1 + CODFIL1 + NUMNF1 + SERINF1` → `FRSAID.SEMP + SFIL + SNUMDOC + SSERIE` — **NF de venda original** (comentário explícito no
  código como equivalente a `FTROCAS.REMP + RFIL + RNFORI + RSERIE`).
- `CODEMP2 + CODFIL2 + NUMNF2 + SERINF2` → NF da **1ª troca** (nova NF de venda emitida na troca, provavelmente `FRSAID` novamente).
- `CODEMP3 + CODFIL3 + NUMNF3 + SERINF3` → NF da **2ª troca**.
- `CODCAMPA` → `ESERVCORT.ECOD_CAMPA`.
- `CODPROD` → `ECADMAT` / `FTROCAS_CP.CNFCOD`/`CDVCOD`.
- `CODCERT` → `FRSERV_TMP.GCERT`.

### Rotinas .prg relevantes
- `ganlib3.prg` — implementação completa da regra de negócio: `GrvSupDigCort()` (grava/atualiza controle ao identificar produto com
  cortesia em uma venda ou troca) e `TemTranSupDig()` (consulta se já houve transferência de cortesia para aquele produto/cliente),
  ambas em torno da linha 68180-68520.
- `caixa_lib.prg` / `caixa_lib_old.prg` — consulta `SUPDIGCORT` ao processar devolução, para saber se a NF envolvida já tinha cortesia
  de suporte digital vinculada (linhas ~12760-13270).

### Observações / Inferências assumidas
- Esta é a tabela mais claramente documentada por comentário de código-fonte dentro de todo o domínio: o comentário
  `// FTROCAS->REMP + FTROCAS->RFIL + FTROCAS->RNFORI + FTROCAS->RSERIE` em `ganlib3.prg:68271` confirma explicitamente a
  correspondência entre a chave 1 de `SUPDIGCORT` e os campos de `FTROCAS`.
  - Regra de negócio (`ganlib3.prg:68496,68515`, comentário do próprio autor): *"tem q ser 1 única vez mesmo?????? se trocar o prod 2
    vezes perde a cortesia na 2a x"* — ou seja, a cortesia é concedida apenas na primeira troca do produto; a partir da segunda troca,
    o cliente perde o direito. Isso é tratado como **regra de negócio confirmada, mas com incerteza reconhecida pelo próprio
    desenvolvedor original** (comentário com interrogações no código-fonte).

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    FTROCAS ||--o{ FTROCAS_CP : "possui itens"
    FTROCAS ||--o{ FTROCAS_D : "possui numeros de serie"
    FTROCAS ||--o{ FTROCAS_ORM : "gera ordens de coleta"
    FTROCAS ||--o| FTROCAS_BI : "exporta para BI"
    FTROCAS }o--|| FRSAID : "originada de NF de venda"
    FTROCAS }o--|| SCADGER : "cliente"

    FTROCAS_ORM ||--o{ FTROCAS_NF : "gera NF devolucao PJ"
    FTROCAS_ORM }o--|| FTROCAS : "pertence a ficha"

    FTROCAS_NF }o--|| ERENT : "gera remito de entrada"

    FTROCAS_CP }o--|| FTROCAS_D : "numeros de serie do item"
    FTROCAS_CP }o--o| FRSDV : "vinculado a devolucao parcial (via NF/produto)"

    FRSAID ||--o{ FRSCOMP : "itens da NF"
    FRSCOMP ||--o{ FRSDV : "devolucoes parciais do item"
    FRSAID ||--o{ FRSDV : "devolucoes da NF"

    ERENT ||--o{ EDEVPROD : "gera pendencia de entrada fisica"
    FRSCOMP ||--o{ EDEVPROD : "item pendente de entrada"

    FDEVFOR }o--|| FRSAID : "NF de devolucao ao fornecedor"
    FDEVFOR }o--|| PDEVFOR : "alimentada por"

    FRSERV_TMP }o--|| FRSERV_C : "classificado contabilmente"
    FRSERV_TMP }o--|| FAGINST : "agenda instalacao (GIDAGENDA=AGEI)"
    FRSERV_TMP }o--o| ESERVCORT : "elegivel a campanha cortesia (GCODS)"

    FAGINST ||--o{ FAGLOG : "historico de alteracoes"

    ESERVCORT ||--o{ ESERVCORT_CP : "produtos elegiveis"
    ESERVCORT ||--o{ SUPDIGCORT : "utilizacoes da cortesia"
    ESERVCORT_CP }o--|| ESERVCORT : "campanha"

    SUPDIGCORT }o--|| FTROCAS : "NF original = FTROCAS.RNFORI"
    SUPDIGCORT }o--o| FRSERV_TMP : "certificado do servico"

    FTROCAS {
        number REMP PK
        number RFICH PK
        char RFIL
        char RTIP
        number RTIP_TROCA
        char RFLAG
        number RNFORI FK
        char RCLI FK
        number RORM FK
    }
    FTROCAS_CP {
        number CEMP PK
        number CFICH PK
        char CNFCOD PK
        number CDV
        number CQTE
    }
    FTROCAS_ORM {
        number REMP PK
        number RORM PK
        number RFICH FK
        char RCLI FK
        number RCANC
    }
    FTROCAS_D {
        number DEMP PK
        number DFICHA PK
        char DCODPRO
        char DNRSERIE
    }
    FTROCAS_NF {
        number NEMP PK
        char NFIL PK
        number NFICHA PK
        char NCODCLI PK
    }
    FTROCAS_BI {
        number NUM_FICHA
        char PRODUTO
    }
    FRSDV {
        number DVEMP PK
        char DVFIL PK
        number DVNFVEN FK
        char DVSERIEVEN FK
        char DVCOD
        number DVQTE
    }
    EDEVPROD {
        number DEMP PK
        char DFIL PK
        number DNFDEV FK
        char DSERIE FK
        char DCOD
        number DQTE
    }
    FDEVFOR {
        char FILIAL
        number NF_COMPRA
        char FORNECEDOR
        char CODPRO
        number NF_DEVOL FK
    }
    FRSERV_C {
        number CHAVESERV PK
        char TIPOSERV PK
        number CODGRUPO
    }
    FRSERV_TMP {
        number GCERT PK
        number GEMP
        char GFIL
        char GSERV
        number GNF
        number GIDAGENDA FK
    }
    FAGINST {
        string AGEI PK
        number AGEMP
        char AGFIL
        number AGNF
        char AGSERIE
    }
    FAGLOG {
        number AGEMP
        char AGFIL
        number AGNF
        char AGSERIE
        date AGDATAEV
    }
    ESERVCORT {
        number ECOD_CAMPA PK
        char ETIPO
        char ESTATUS
        date EDATA_INI
        date EDATA_ENC
    }
    ESERVCORT_CP {
        number ECOD_CAMPA PK,FK
        char ECOD_PROD PK
        number EQUANT
        number ESALDO
    }
    SUPDIGCORT {
        number CODEMP1 PK
        char CODFIL1 PK
        number NUMNF1 PK
        char SERINF1 PK
        char CODPROD
        number CODCAMPA FK
    }
```
