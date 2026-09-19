# Domínio: Estoque, Movimentação e WMS

> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour do sistema GAN (`PROBLEMASEMELHORIAS/gan2`, raiz `.prg`, ~1436 arquivos), sem acesso a DDL. Evidências: `ALIAS->CAMPO`, `DbSetOrder()/DbSeek()`, comentários de índice no próprio código, e queries SQL embutidas (`Query()`/`QueryH()`).
>
> Fonte primária validada: `docs-claude/appendix/_consolidado_analises_legadas.md` (seções `CALC_ESTDIA_FILIAL_README`, `DIAGNOSTICO_PROBLEMA_ESTOQ`, `ALTERACOES_NOVO_EST_DIA`, `RELATORIO_SCQA_CALC_ESTDIA`, `CORRECAO_FINAL_QUERY`), cruzada com `calc_estdia.prg` (lido integralmente).
>
> **NOTA CRÍTICA DE PERFORMANCE (já validada em produção):** a tabela `EMOVIMTO` (alias `emov`) tem índice 01 por `MEMP+MFIL+MCOD+MMOV+DTOS(MDT)+STR(MDOCN,9)`. Buscas por produto usando esse índice (ou sem índice/JOIN sem hint) causam **full table scan** (degradação 100x+). Para buscas por produto usar sempre o **índice 03**: `STR(MEMP,1)+MFIL+MCOD+DTOS(MDT)`.
>
> Campos `CHAR` no Oracle vêm com padding de espaços — comparações/concatenações de chave (ex.: `EFAB+ECOD` vs `MCOD`) que não usam `RTRIM()`/`TRIM()` falham silenciosamente em `JOIN`/`GROUP BY` (ver `DIAGNOSTICO_PROBLEMA_ESTOQ.md`).

---

## ESTOQ

**Propósito de negócio:** Saldo de estoque por produto/filial — é a "foto" de fechamento mensal (campos `_INI`) e o saldo corrente pós-movimentações (campos `_ATU`), incluindo quantidades por localização física dentro do CD/loja (ruas M/D/Q/A/I/J/K/P/B/V/X) e reservas/bloqueios.
**Prefixo de campos:** `E` (ex.: `EEMP`, `EFIL`, `ECOD`, `EQTE_INI`)
**Chave de consulta / índice principal:** Índice 01 — `STR(EEMP,1) + EFIL + EFAB + ECOD` (busca por empresa+filial+produto; `EFAB+ECOD` juntos formam o código de 14 posições do produto, equivalente ao `PRODUTO`/`MPROD` de `MAT`)
**Outros índices relevantes:**
- Índice 02 — `STR(EEMP,1)+EFIL+ELIN+EPROD+EFAB+ECOD` — busca por linha de produto dentro da filial (comentário em `calcula_otb.prg:145`)
- Índice 03 — `DTOS(EDTPRICM)` — busca por data da primeira compra do produto (`gan_supply.prg:1931` — `dbseek(dtos(dDataConf),.t.)`, uso parcial soft-seek)
- Índice 04 — `STR(EEMP,1)+EFAB+ECOD` — busca por empresa+produto **sem filial** (agrega todas as filiais de um produto; `rpreco_simpl.prg:1264`)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EEMP | NUMBER(1) | Não | Código da empresa | `Str(eemp,1)` em dezenas de seeks |
| EFIL | CHAR(2) | Não | Filial/CD | uso em chave de índice |
| EFAB | CHAR(2) | Não | Prefixo/fabricante do código do produto (parte 1 de 14) | `estoq->efab+estoq->ecod` |
| ECOD | CHAR(12) | Não | Código do produto (parte 2 de 14) | idem |
| ELIN | CHAR(2) | Sim | Linha do produto (FK conceitual p/ `ELINHA.NCOD`) | `gan_supply.prg:1509` |
| EPROD | CHAR(?) | Sim | Código curto do produto (`MAT->MPROD`), usado em comparação com `MAT` | `gan_89.prg:32258` |
| EQTE_INI | NUMBER (precisão não confirmada) | Sim | Quantidade em estoque **no fechamento mensal** — usar para saldo inicial em cálculos de estoque diário | `_consolidado...md` linha 5074 |
| EQTE_ATU | NUMBER | Sim | Quantidade **atual** (já inclui todas as movimentações pós-fechamento) — **NÃO somar com EMOVIMTO** (duplicaria) | `_consolidado...md` linha 5075, 5144 |
| EMED_INI | NUMBER(p,4 provável) | Sim | Preço médio no fechamento | `_consolidado...md` linha 5078 |
| EMED_ATU | NUMBER | Sim | Preço médio atual | `_consolidado...md` linha 5079 |
| EVR_INI | NUMBER | Sim | Valor total do estoque no fechamento (`EQTE_INI * EMED_INI`) | `calc_estdia.prg:85` |
| EVR_ATU | NUMBER | Sim | Valor total atual | `_consolidado...md` linha 5083 |
| EQTT_INI / EQTT_ATU | NUMBER | Sim | Quantidade total (variante usada em `cor_est2/3.prg`, correção manual de estoque) | `cor_est3.prg:357-358,505` |
| EVRT_INI / EVRT_ATU | NUMBER | Sim | Valor total (par de `EQTT_*`) | idem |
| EDEMO | NUMBER | Sim | Quantidade em demonstração (loja) — usado como "rua M" em `calc_estdia.prg` (`a.edemo AS qtdm`) | `calc_estdia.prg:83`, `cor_est3.prg:507` |
| EDANIF | NUMBER | Sim | Quantidade danificada — usado como "rua D" em `calc_estdia.prg` (`a.EDANIF AS eqtdd`) | `calc_estdia.prg:84`, `cor_est3.prg:508` |
| ELOCI, ELOCJ, ELOCK, ELOCP, ELOCB, ELOCV, ELOCQ, ELOCS, ELOCT, ELOCU, ELOCX | NUMBER | Sim | Quantidades por rua/localização física específica do CD (ruas I, J, K, P, B, V, Q, S, T, U, X — nomenclatura de layout de armazém) | `cor_est3.prg:511-517`, `cgigan_metodo.prg:597-599` |
| BLOQ1 | NUMBER | Sim | Quantidade bloqueada/reservada (tipo 1) | `api-reservation.prg:246,483` |
| BLOQ2 | NUMBER | Sim | Quantidade bloqueada/reservada (tipo 2) | `cancelareserva.prg` |
| NFPEND | NUMBER | Sim | Quantidade em NF pendente (recebimento a caminho) | `cor_nfpend.prg:400-402`, `edi.prg:1678` |
| EDT_ENT | DATE | Sim | Data da última entrada | `cor_est3.prg:362` (comentado, mas campo existe) |
| EDT_SAI | DATE | Sim | Data da última saída | `cor_est3.prg:363` |
| EDT_VM | DATE | Sim | Data da última venda (varejo) | `calc_ultvm.prg:78` |
| EDT_VMTAB | DATE | Sim | Data da última venda por tabela | `calc_ultvm.prg:80,86` |
| EDTPRICM | DATE | Sim | Data da primeira compra do produto na filial | `gan_supply.prg` (índice 03) |
| EQT_MAX / EQT_MIN / EQT_SEG | NUMBER | Sim | Estoque máximo / mínimo / de segurança (parâmetros de reposição) | `gan_1.prg:52469` |
| ERUPPRO | NUMBER | Sim | Indicador/percentual de ruptura do produto | `gan_supply.prg:1524` (`Tmp_Ruptur->Ruptura := Estoq->eruppro`) |
| EQTEBASE | NUMBER | Sim | Quantidade base (uso em EDI/faturamento) | `edifat.prg:572,586` |
| ECONS | NUMBER | Sim | Consumo (usado para atualizar `MRT_ATU` do produto) | `gan_1.prg:81847` |
| ECONS_MED | NUMBER | Sim | Consumo médio | `gan_1.prg:81847`, `gan_467.prg:56105` |
| ECFAB | ? | Sim | Campo relacionado a fabricante (uso pontual) | `estoq->ecfab` (grep de campo, sem contexto aprofundado) — **[INFERÊNCIA]** |
| EBCMIPI / EMEDIPI | NUMBER | Sim | Base de cálculo / preço médio de IPI | grep de campo — **[INFERÊNCIA]** |
| EUF | CHAR(2) | Sim | UF de referência do estoque (regime especial) | `estoq->euf` |
| MRT_ANT | NUMBER | Sim | Valor de referência anterior (reposição) | `estoq->mrt_ant` |
| RPED | NUMBER | Sim | Pedido de referência | `estoq->rped` |
| QTDWMS | NUMBER | Sim | Quantidade segundo o WMS (conciliação) | `estoq->QTDWMS` |
| QTD_2003..QTD_2008 / VR_2003..VR_2008 | NUMBER | Sim | Séries históricas anuais de quantidade/valor (auditoria/livros fiscais antigos) | grep de campo — **[INFERÊNCIA]**, provável uso em `sintegra`/livros fiscais |
| SR_RECNO | NUMBER | Sim | RECNO técnico usado na migração para Oracle (ponteiro de registro DBF legado) | `rpreco_simpl.prg` |
| SLD_ORIG/SLD_NOVO, VLR_ORIG/VLR_NOVO, MED_ORIG/MED_NOVO, VLR_DESVAL | NUMBER | Sim | Campos de auditoria/journal de correção manual de saldo (rotina de ajuste de estoque) | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `EFAB+ECOD` → `MAT.MFAB+MAT.MCOD` (produto) — busca feita via `Mat->(dbsetorder(1),dbseek(Estoq->efab+Estoq->ecod))`
- `ELIN` → `ELINHA.NCOD` (linha de produto) — `ELinha->(dbsetorder(1), dbSeek(Estoq->elin))`
- `EEMP+EFIL` → `GANEMP.GCOD+GANEMP.GFILIAL` (filial/empresa)
- `EEMP+EFIL+ECOD` é a base para `EST_DIA` (saldo inicial de fechamento usado em `calc_estdia.prg`)
- Relaciona-se com `EMOVIMTO` como par saldo-inicial + movimentações (nunca somar `EQTE_ATU` com `EMOVIMTO`, pois duplica)

### Rotinas .prg relevantes
- `calc_estdia.prg` — usa `ESTOQ` como saldo inicial (`EQTE_INI`, `EVR_INI`, `EDEMO`, `EDANIF`) para montar `EST_DIA`
- `cor_est3.prg` / `cor_est2.prg` — rotina de correção/recálculo manual de saldos de estoque (grava `ELOCI..ELOCX`, `EDEMO`, `EDANIF`, `NFPEND`, `EQTT_ATU`, `EVRT_ATU`)
- `despack.prg` — despacho/expedição, lê `ESTOQ` para validar disponibilidade (`nfpend`, `edanif`, `edemo`)
- `gan_wms.prg` — integração WMS, posiciona em `ESTOQ` por `EEMP+EFIL+PRODUTO`
- `gan_supply.prg` — ruptura de produto (`ERUPPRO`), relatório de primeira compra (`EDTPRICM`, índice 03)
- `rot_medmovel.prg` — cálculo de preço médio móvel
- `cor_media.prg` — atualização de preço médio a partir de `EMOVIMTO`
- `rpreco_simpl.prg` — reprecificação simplificada, consulta `ESTOQ` por índice 04 (empresa+produto, todas filiais)

### Observações / Inferências assumidas
- `EFAB(2)+ECOD(12)` = 14 caracteres, o mesmo formato de `MCOD` em `EMOVIMTO` — mas em Oracle os campos `CHAR` exigem `RTRIM()`/`TRIM()` na concatenação para casar corretamente (bug documentado em `DIAGNOSTICO_PROBLEMA_ESTOQ.md`).
- A migração para Oracle está em curso e é parcial: código tem `IF isTableOracle("estoq")` alternando entre DBF nativo (com `DbSetOrder`) e acesso via `Query()`/SQL puro — ambos os caminhos convivem no mesmo sistema.
- Campos `ECFAB`, `EBCMIPI`, `EMEDIPI`, `QTD_200x`/`VR_200x`, `SLD_ORIG/NOVO` etc. têm baixíssima frequência de uso no grep e não foram lidos em contexto — **[INFERÊNCIA]** quanto a tipo/propósito exato.

---

## EMOVIMTO (alias `emov`)

**Propósito de negócio:** Livro-razão (ledger) de todas as movimentações físicas de estoque — entradas, saídas, transferências, ajustes de inventário, devoluções — por produto/filial/data. É a tabela transacional que, somada ao saldo de fechamento em `ESTOQ`, produz o saldo diário em `EST_DIA`.
**Prefixo de campos:** `M`
**Chave de consulta / índice principal:** **Índice 03** — `STR(MEMP,1) + MFIL + MCOD + DTOS(MDT)` — **USAR ESTE para busca por produto** (confirmado como correção de performance em produção; índice 01 nessa mesma busca causa full table scan)
**Outros índices relevantes:**
- Índice 01 — `STR(MEMP,1) + MFIL + MCOD + MMOV + DTOS(MDT) + STR(MDOCN,9)` — busca por produto+tipo de movimento+data+documento (mais seletivo, mas errado para varredura de histórico por produto)
- Índice 02 — `MEMP+MFIL+MCOD+MRUA+MBOX+DTOS(MDT)` **[INFERÊNCIA]** — usado em relatórios WMS de movimentação por rua/box (`bi_exporta_estoque.prg:570`)
- Índice 04 — `STR(MEMP,1)+MFIL+DTOS(MDT)+MCOD` — busca por filial+data (varredura de todas as movimentações de um dia), confirmado por comentário em `ganlib5.prg:12465` e `verif_emovimto.prg:236,1156`
- Índice 05 — `STR(MEMP,1)+MFIL+DTOS(MDT)` **[INFERÊNCIA]** — busca só por filial+data, sem produto (`gerabitsys.prg:131`)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| MEMP | NUMBER(1) | Não | Empresa | chave de índice |
| MFIL | CHAR(2) | Não | Filial | chave de índice |
| MCOD | CHAR(14) | Não | Código do produto (equiv. `EFAB+ECOD` de `ESTOQ`) | chave de índice |
| MDT | DATE | Não | Data do movimento | chave de índice, `DTOS(MDT)` |
| MMOV | CHAR(2) | Não | Tipo de movimento (código, FK para `ECADMOV.TCOD`) | `_consolidado...md` linha 9301, `calc_estdia.prg:109-113` |
| MDOCN | NUMBER(9) | Sim | Número do documento (nota fiscal/pedido) de origem do movimento | `_consolidado...md` linha 9303 |
| MQTE | NUMBER | Sim | Quantidade movimentada (sempre positiva; sinal decidido por `MFUNC`) | `calc_estdia.prg:104` (`CASE WHEN mfunc='E' THEN mqte ELSE -mqte`) |
| MVAL | NUMBER | Sim | Valor da movimentação (positivo; sinal por `MFUNC`) | `calc_estdia.prg:107` |
| MFUNC | CHAR(1) | Não | Função: `E`=Entrada, `S`=Saída | `_consolidado...md` linha 9270, `calc_estdia.prg:104` |
| MRUA | CHAR(1) | Sim | Rua de destino/origem do movimento: `M`=Matriz/loja, `D`=Depósito (usadas em `calc_estdia.prg` para `ERUA_M`/`ERUA_D`); outras ruas possíveis (Q, A, etc., ver `ESTOQ.ELOC*`) | `calc_estdia.prg:105-106` |
| MBOX | CHAR(?) | Sim | Box/posição dentro da rua (WMS) | `cor_nf_emovimto.prg:162` (`MBOX := frscomp->RSBOX`) |
| MSERIE | CHAR(2) | Sim | Série do documento fiscal de origem | `cor_nf_emovimto.prg:165` |
| MCODFC | CHAR(?) | Sim | Código do fornecedor/cliente (`TFOR`/`SCLI`) associado ao movimento | `cor_nf_emovimto.prg:150,198,292` |
| MDOCTIP | CHAR(2) | Sim | Tipo de documento de origem (ex.: `NE`=Nota Entrada, `NS`=Nota Saída) | `cor_nf_emovimto.prg:151,199,293` |
| MDOCEXT | NUMBER | Sim | Número de documento externo/nota fiscal | `cor_nf_emovimto.prg:163` |
| MDTEXT | DATE | Sim | Data de emissão do documento externo (`ERENT->TDTINT`) | `cor_nf_emovimto.prg:164` |
| MOC | ? | Sim | Campo de controle/observação (uso pontual) | `cor_media2016.prg:98` — **[INFERÊNCIA]** |
| MUSER | CHAR | Sim | Usuário que gerou o movimento | `confront_rs.prg:158` |
| MTR_ID | ? | Sim | Identificador de transferência (relaciona a `TRANSFEXT`/`TRANSFINT` ou romaneio) | grep de campo — **[INFERÊNCIA]** |
| MFAB | CHAR(2) | Sim | Prefixo/fabricante (redundante a `MCOD`, uso pontual) | grep de campo — **[INFERÊNCIA]** |
| ULTMOV | ? | Sim | Flag/indicador de "último movimento" | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `MMOV` → `ECADMOV.TCOD` — tipo de movimento; `ECADMOV.TC_EST` indica se o tipo de movimento **conta ou não para o estoque** (`TC_EST=0` conta; usado como filtro em `calc_estdia.prg:113`: `AND c.tc_est = 0`)
- `MEMP+MFIL+MCOD` → `ESTOQ.EEMP+EFIL+EFAB+ECOD` (mesmo produto/filial)
- `MDOCN+MSERIE` → `FRSAID.SNUMDOC+SSERIE` (nota de saída/venda) quando `MDOCTIP='NS'`
- `MDOCEXT+MSERIE` → `ERENT.TDOCEXT+TSERIE` (nota de entrada) quando `MDOCTIP='NE'`
- `MCODFC` → `ERENT.TFOR` (fornecedor) ou `FRSAID.SCLI` (cliente), dependendo do tipo

### Rotinas .prg relevantes
- `calc_estdia.prg` — consumidor principal: soma `MQTE`/`MVAL` por produto/filial/dia para compor `EST_DIA` (`UNION ALL` com `ESTOQ`)
- `cor_nf_emovimto.prg` — geração de registros de `EMOVIMTO` a partir de notas fiscais de entrada/saída
- `bi_exporta_estoque.prg` — extração de BI/analytics de movimentação por rua/box (usa índices 02/03)
- `verif_emovimto.prg` — auditoria/verificação de consistência de `EMOVIMTO` (usa índices 01 e 04)
- `cor_media.prg` / `cor_media2016.prg` — recomputo de preço médio a partir do histórico de movimentos
- `despack.prg` — grava movimento de saída no despacho/expedição (índice 03)
- `corretor_nfe.prg` — corretor/estorno de NF-e, navega `EMOVIMTO` via índice 03 a partir de itens de `FRSCOMP`
- `mrp_acu.prg` — MRP/acumulado de consumo, varre `EMOVIMTO` por índice 04

### Observações / Inferências assumidas
- Este é o achado mais crítico e já validado em produção: **qualquer nova rotina que busque `EMOVIMTO` por produto deve usar `DbSetOrder(3)`** (`MEMP+MFIL+MCOD+DTOS(MDT)`); usar índice 01 ou fazer `JOIN` sem hint de índice equivalente causa full table scan (ver `_consolidado_analises_legadas.md`, seção "Índice EMOVIMTO Incorreto").
- O sinal de `MQTE`/`MVAL` **não é armazenado diretamente** — é derivado de `MFUNC` (`E`/`S`) em tempo de consulta.
- `MRUA` só assume valores `M`/`D` nos exemplos localizados em `calc_estdia.prg`, mas `ESTOQ` tem localizações adicionais (`ELOCI/J/K/P/B/V/Q/S/T/U/X`), sugerindo que `MRUA` pode assumir mais valores em outras rotinas — **[INFERÊNCIA]** não exaustivamente confirmada.

---

## ESTOQRES

**Propósito de negócio:** Reserva de estoque por pedido/sessão de venda (inclusive e-commerce) — controla quanto de um produto está reservado (bloqueado para outros pedidos) antes da efetiva baixa em `EMOVIMTO`/`ESTOQ`.
**Prefixo de campos:** `R`
**Chave de consulta / índice principal:** Índice 01 — `STR(REMP,1) + RFIL + STR(RPED,7) + RTAB + RCOD` (busca por pedido)
**Outros índices relevantes:**
- Índice 02 — `RTAB + RCOD + RSESSAO` — busca por produto+sessão (usado quando não se conhece o pedido, ex. carrinho ainda não fechado)
- Índice 03 — `RRESNFE` — busca pela referência da reserva/pedido do site (ex.: `Dbseek(alltrim(cPedidoSite))`, com fallback prefixado `"AZ_"`)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REMP | NUMBER(1) | Não | Empresa | índice 01 |
| RFIL | CHAR(2) | Não | Filial | índice 01 |
| RPED | NUMBER(7) | Não | Número do pedido | índice 01 |
| RTAB | CHAR(2) | Não | Tabela de venda | índice 01/02 |
| RCOD | CHAR(14) | Não | Código do produto | índice 01/02 |
| RQTE | NUMBER | Sim | Quantidade reservada | uso geral em `ApagaReservaTecnica` |
| RRUA | CHAR | Sim | Rua onde a reserva foi feita | `ESTOQRES->RRUA` |
| RBOX | CHAR | Sim | Box da reserva (WMS) | `ESTOQRES->RBOX` |
| RSESSAO | CHAR | Sim | Sessão de venda/carrinho (e-commerce) | índice 02 |
| RRESNFE | CHAR | Sim | Referência externa da reserva (pedido do site, prefixo `"AZ_"` para marketplace/parceiro) | índice 03, `monitora_reserva.prg:750-752` |
| RLANC | ? | Sim | Data/hora ou sequência de lançamento | grep de campo — **[INFERÊNCIA]** |
| RFIL_PED | CHAR(2) | Sim | Filial do pedido (pode diferir de `RFIL`, a filial de atendimento) | grep de campo — **[INFERÊNCIA]** |
| RUSER | CHAR | Sim | Usuário que efetuou a reserva | `ESTOQRES->RUSER` |
| RTIME | ? | Sim | Hora da reserva | `ESTOQRES->RTIME` |
| SR_RECNO | NUMBER | Sim | RECNO técnico (Oracle) | `ganlib1.prg` (SQL com `sr_recno`) |

### Relacionamentos
- `REMP+RFIL+RCOD` → `ESTOQ.EEMP+EFIL+EFAB+ECOD`
- `RPED+RTAB` → pedido de venda (tabela de pedidos, fora do escopo deste domínio)
- `RRESNFE` → pedido do site/e-commerce (integração externa)

### Rotinas .prg relevantes
- `despack.prg` — consulta reservas por índice 02 durante separação/despacho
- `ganlib1.prg` — motor de reserva/baixa de reserva técnica (`ApagaReservaTecnica`)
- `libintegra.prg` — integração (evita reservar o mesmo item duas vezes)
- `monitora_reserva.prg` — monitoramento de reservas de pedidos do site (índice 03)
- `cor_pedidos_sem_hex_res.prg` — correção de pedidos sem reserva de hexa/IMEI associada

### Observações / Inferências assumidas
- Convive com migração parcial para Oracle (`lestoqresOracle`), com queries SQL equivalentes aos mesmos índices.
- `RLANC`, `RFIL_PED` pouco usados nos arquivos varridos — tipos não confirmados.

---

## EMOVCEL

**Propósito de negócio:** Controle de rebate/comissão de venda de linhas de celular (planos/contratos de operadoras) — **não é movimentação física de mercadoria**, e sim um "livro" de status de pagamento/repasse de rebate por venda de plano celular (status `AB`=Aberto, `LB`=Liberado, `CO`=Confirmado, `DV`=Devolvido, `CN`=Cancelado). Foi incluída no domínio de estoque/movimentação por nomenclatura (`E-MOV-CEL`), mas seu uso real observado no código é **contábil/financeiro** (ligação com `contabiliza()`/`recontab()` e `ERENT`).
**Prefixo de campos:** `M`
**Chave de consulta / índice principal:** Não foi localizado `DbSetOrder` explícito nos 4 arquivos que a referenciam; acesso predominante é sequencial (`tb("emovcel")` + `sele emovcel` + varredura) ou via `Query()`/`isTableOracle("emovcel")` (SQL puro). **[INFERÊNCIA]**: chave lógica de negócio é `MTIPO+MCANC+STR(MEMP,1)+MFIL+STR(MDOCTO,9)+MSERIE+MCONTROLE` (usada para montar `cChave` em `libcontabil.prg:4091,4096,4100`).
**Outros índices relevantes:** Nenhum confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| MEMP | NUMBER(1) | Não | Empresa | `libcontabil.prg:4082` |
| MFIL | CHAR(2) | Não | Filial | idem |
| MDOCTO | NUMBER(9) | Não | Número do documento (venda) | idem |
| MSERIE | CHAR(2) | Sim | Série do documento | idem |
| MDT | DATE | Sim | Data do movimento/venda | `libcontabil.prg:4078` (filtro por período) |
| MTIPO | CHAR(1) | Não | Tipo: `S` (Saída/venda) ou outro | `libcontabil.prg:4090` |
| MCANC | CHAR(1) | Sim | Indicador de cancelamento (`S`/`N`) | `emovcel->mtipo="S" .and. emovcel->mcanc="N"` (`gan_23f.prg:58518`) |
| MCODPRO | CHAR(14) | Sim | Código do produto/plano | `libcontabil.prg:4015` |
| MCONTROLE | CHAR | Sim | Número de controle interno | chave de negócio |
| MCONTRATO | CHAR | Sim | Número do contrato da operadora | `gan_23f.prg:58627` |
| MSTATUS | CHAR(2) | Sim | Status: `AB`, `LB`, `CO`, `DV`, `CN` | `gan_23f.prg:58368,58458,58517` |
| MVALPGT | NUMBER | Sim | Valor do pagamento/rebate | `gan_23f.prg:58369,58520` |
| MVALSIS | NUMBER | Sim | Valor no sistema (referência) | `gan_23f.prg:58627` |
| MCLUCRO | NUMBER | Sim | Valor de comissão/lucro | grep de campo |
| MTIPPGT | CHAR(2) | Sim | Tipo de pagamento (`AD`,`AC`,`FI`,`PR`) | `libcontabil.prg:4086` |
| MHEXA | CHAR | Sim | Código hexa/IMEI do aparelho vinculado ao plano | `libcontabil.prg:4113`, `gan_23f.prg:58627` |
| MDDD / MFONE | CHAR | Sim | DDD e número da linha celular | `gan_23f.prg:58627` |
| MFLAGCTB / MFLAGCTBCN | CHAR/LOGICAL | Sim | Flags de contabilização (normal / de cancelamento) | `libcontabil.prg` |
| MDOCTOCOBR | ? | Sim | Documento de cobrança relacionado | grep de campo — **[INFERÊNCIA]** |
| MRELOPER | ? | Sim | Relação com operadora | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `MEMP+MFIL+MDOCTO` → `ERENT.` (nota de entrada) e `FRSAID` (nota de saída) via `DbSetOrder(1), DbSeek(str(memp,1)+mfil+str(mdocto,9))`
- `MHEXA` → `HEX_EST.EHEX` (aparelho celular vinculado ao plano)

### Rotinas .prg relevantes
- `libcontabil.prg` — contabilização/recontabilização de rebate de celular (SAP)
- `gan_23f.prg` — tela de liberação/status de rebate de celular (fluxo `AB→LB→CO/DV→CN`)
- `relpca.prg` — relatório de PCA (provavelmente "Prestação de Contas/Apuração")
- `ganlib2.prg` — funções de apoio ao módulo de rebate

### Observações / Inferências assumidas
- Apesar do nome sugerir "movimentação de estoque celular", o uso real é **financeiro/comissionamento**, não controle de quantidade física. Documentado aqui por integridade do escopo solicitado, mas recomenda-se reclassificar este domínio como "financeiro/comissões" em uma futura reestruturação da documentação.
- Nenhum `DbSetOrder` numérico foi encontrado — pode ser tabela nativamente pequena (acesso sempre sequencial) ou já 100% migrada para Oracle com acesso via `Query()`.

---

## EMOVREB

**Propósito de negócio:** Detalhe (linha a linha, por produto) das movimentações de rebate — contrapartida "granular" de `EMOVCEL`/`EMOVREBTOT`, ligando produto, quantidade, valores e a ficha de rebate.
**Prefixo de campos:** `M`
**Chave de consulta / índice principal:** Índice 01 — `MTIPO+MCANC+STR(MEMP,1)+MFIL+STR(MDOCTO,9)+MSERIE+MCODPRO` (comentário explícito em `gan_23f.prg:16995` e `ganlib5.prg:54021`)
**Outros índices relevantes:** Nenhum outro confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| MEMP | NUMBER(1) | Não | Empresa | índice 01 |
| MFIL | CHAR(2) | Não | Filial | índice 01 |
| MDOCTO | NUMBER(9) | Não | Documento | índice 01 |
| MSERIE | CHAR(2) | Sim | Série | índice 01 |
| MCODPRO | CHAR(14) | Não | Código do produto | índice 01 |
| MTIPO | CHAR(1) | Não | Tipo de movimento | índice 01 |
| MCANC | CHAR(1) | Sim | Cancelado (S/N) | índice 01 |
| MDT | DATE | Sim | Data do movimento | grep de campo |
| MHORA | CHAR/NUMBER | Sim | Hora do movimento | grep de campo |
| MQTE | NUMBER | Sim | Quantidade | grep de campo |
| MVRUNIT | NUMBER | Sim | Valor unitário do rebate | grep de campo |
| MVRUNITNF | NUMBER | Sim | Valor unitário na nota fiscal | grep de campo |
| MCODRETR | NUMBER | Sim | Código de retorno/retenção (FK para `ECREBPOS.ECODRETR`, ver `EMOVREBTOT`) | `ganlib2.prg:34947` (uso análogo em `EMOVREBTOT`) |
| MFICHAREB | ? | Sim | Ficha de rebate associada | grep de campo — **[INFERÊNCIA]** |
| MCONTROLE | CHAR | Sim | Controle interno | grep de campo |
| MFLAGCTB | CHAR/LOGICAL | Sim | Flag de contabilização | grep de campo |
| MPISCOF | NUMBER | Sim | Valor/base de PIS/COFINS do rebate | grep de campo |

### Relacionamentos
- `MEMP+MFIL+MDOCTO+MSERIE` → `ERENT`/`FRSAID` (documento fiscal de origem)
- `MCODPRO` → `MAT` (produto)
- `MCODRETR` → `ECREBPOS.ECODRETR` (tabela de política/parâmetro de rebate, fora de escopo)

### Rotinas .prg relevantes
- `ganlib3.prg` / `ganlib3_new.prg` / `ganlib3_old*.prg` — geração de registros de rebate por item
- `gan_23f.prg` — consulta de rebate por produto/documento
- `ganlib5.prg` — apuração/consolidação de rebate

### Observações / Inferências assumidas
- Muitos campos identificados apenas via grep isolado (sem leitura de contexto de arquivo completo) — marcados `[INFERÊNCIA]`.

---

## EMOVREBTOT

**Propósito de negócio:** Totalização/consolidação do rebate por código de retorno (`ECODRETR`) e tabela de venda — visão agregada de `EMOVREB`, usada para conferência e contabilização em lote.
**Prefixo de campos:** `M` (mais campos "sem prefixo" `TAB`, `SUBTAB`, `TABORIG`, `VALOR`, `LINHA` — possíveis aliases/campos calculados na mesma área de trabalho)
**Chave de consulta / índice principal:** Índice 01 — `"RN1"+STR(ECODRETR,6)` (prefixo fixo `"RN1"` + código de retorno), conforme `ganlib2.prg:34947`
**Outros índices relevantes:** Nenhum outro confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| MEMP | NUMBER(1) | Não | Empresa | uso geral |
| MTIPO | CHAR(1) | Sim | Tipo | grep de campo |
| MCANC | CHAR(1) | Sim | Cancelado | grep de campo |
| MCODRETR | NUMBER(6) | Não | Código de retorno/retenção — base do índice 01 | índice 01 |
| MCONTROLE | CHAR | Sim | Controle | grep de campo |
| MDATA | DATE | Sim | Data de referência da totalização | grep de campo |
| MLINHA | CHAR(2) | Sim | Linha de produto | grep de campo |
| MSUBTAB | CHAR | Sim | Subtabela de venda | grep de campo |
| MTABELA | CHAR(2) | Sim | Tabela de venda | grep de campo |
| MTABORIG | CHAR(2) | Sim | Tabela de venda de origem | grep de campo |
| MVALOR | NUMBER | Sim | Valor totalizado do rebate | grep de campo |
| MFLAGCTB | CHAR/LOGICAL | Sim | Flag de contabilização | grep de campo |
| LINHA, SUBTAB, TAB, TABORIG, VALOR | (mesmos tipos acima) | Sim | Aparecem sem prefixo `M` — possivelmente aliases de campo (`FieldName` sem prefixo em determinada versão) ou variáveis de memória homônimas capturadas pelo grep | **[INFERÊNCIA]** — necessita confirmação em código-fonte com contexto completo |
| SR_RECNO | NUMBER | Sim | RECNO técnico (Oracle) | `emovrebtot->sr_recno` |

### Relacionamentos
- `MCODRETR` → política/parâmetro de rebate (`ECREBPOS`, fora de escopo)
- Agrega registros de `EMOVREB` (mesma chave de documento/produto, nível sumarizado)

### Rotinas .prg relevantes
- `ganlib2.prg` — consulta/atualização de totais de rebate por `ECODRETR`

### Observações / Inferências assumidas
- Tabela pouco referenciada no código (apenas 8 arquivos); campos sem prefixo `M` merecem validação adicional antes de reescrita — podem não ser campos reais da tabela.

---

## HEX_EST

**Propósito de negócio:** Controle de série/hexa (número de série único, tipicamente IMEI de celulares e outros produtos serializados) por unidade física em estoque — vincula um "hexa" (identificador de unidade) a uma nota fiscal de entrada/saída, pedido, filial e status de conferência.
**Prefixo de campos:** `E`
**Chave de consulta / índice principal:** Contexto-dependente — não há um índice único "principal"; o mais usado para busca por hexa/IMEI é o **Índice 03** (`DbSeek(cHexaPrin)` / `DbSeek(cIMEI)`).
**Outros índices relevantes:**
- Índice 02 — `STR(EEMP,1)+EFIL+STR(ENFV,6)+ESERIE` — busca por nota fiscal de venda (`gan_89.prg:48836`, `corretor_nfe.prg:1138`, `gan_23f.prg:78358`)
- Índice 03 — chave = hexa/IMEI puro (`EHEX`), possivelmente `EEMP+EFIL+EHEX` — **[INFERÊNCIA parcial]** (`ganlib1.prg:6527`, `api-m1.prg:609`)
- Índice 04 — `STR(EEMP,1)+EFIL+STR(ENFTS,6)` — busca por nota fiscal de transferência/entrada (`gan_1.prg:47481`, `gan_23f.prg:54199`)
- Índice 05 — `STR(EEMP,1)+EFIL+STR(EPED,7)` — busca por pedido (`analise_sercon.prg:41`, `gan_89.prg:48935`)
- Índice 06 — uso confirmado (`gan_2.prg:15184,15620`) mas chave não documentada em comentário — **[INFERÊNCIA]**
- Índice 01 — uso confirmado (`gan_2.prg:12288`) mas chave não documentada em comentário — **[INFERÊNCIA]**

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EEMP | NUMBER(1) | Não | Empresa | índices |
| EFIL | CHAR(2) | Não | Filial | índices |
| EFIL_ORI | CHAR(2) | Sim | Filial de origem (quando transferido) | grep de campo |
| ECOD | CHAR(14) | Sim | Código do produto | grep de campo |
| EHEX | CHAR | Não | Número hexa/serial/IMEI da unidade | chave (índice 03), `hex_est->ehex` |
| EICCID | CHAR | Sim | ICCID do chip (para linhas/planos vinculados) | `hex_est->EICCID` |
| ENFV | NUMBER(6) | Sim | Número da nota fiscal de venda | índice 02 |
| ENFTS | NUMBER(6) | Sim | Número da nota fiscal de transferência/entrada | índice 04 |
| ESERIE | CHAR(2) | Sim | Série da nota | índice 02 |
| EPED | NUMBER(7) | Sim | Número do pedido | índice 05 |
| ETAB | CHAR(2) | Sim | Tabela de venda | grep de campo |
| ECONF | ? | Sim | Indicador de conferência | grep de campo |
| EFICONF | ? | Sim | Ficha de conferência | grep de campo |
| EDANIF | ? | Sim | Indicador de danificado | grep de campo — coerente com `ESTOQ.EDANIF` |
| EDEC | ? | Sim | Indicador diverso (não confirmado) | grep de campo — **[INFERÊNCIA]** |
| EDTNFV | DATE | Sim | Data da nota fiscal de venda | grep de campo |
| ENTC | ? | Sim | Campo não confirmado | grep de campo — **[INFERÊNCIA]** |
| EREMITO | ? | Sim | Indicador de remito/devolução (mesmo padrão de `EST_DIA.EREMITO`) | grep de campo — **[INFERÊNCIA]** |
| PDC | ? | Sim | Campo não confirmado | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `EEMP+EFIL+ENFV+ESERIE` → `FRSAID.SEMP+SFIL+SNUMDOC+SSERIE` (nota de venda/saída)
- `EEMP+EFIL+ENFTS` → nota fiscal de transferência/entrada (provavelmente `ERENT` ou `FRTRANS`, fora de escopo)
- `EEMP+EFIL+EPED` → pedido de venda
- `EHEX` → `HEX_RES.RHEX` e `HEX_CP.CHEX` (mesma unidade física rastreada nas três tabelas)

### Rotinas .prg relevantes
- `gan_1.prg` — múltiplos pontos de vínculo/desvínculo de hexa a nota fiscal, inclusive troca de filial (linha 48349+)
- `gan_89.prg` — tela de consulta/gestão de hexas por NF de venda e por pedido
- `corretor_nfe.prg` — correção de vínculo hexa↔NF-e
- `ganlib1.prg` — busca de hexa principal (`cHexaPrin`)
- `api-m1.prg` — API de consulta por IMEI
- `analise_sercon.prg` — análise de série/consignação por pedido

### Observações / Inferências assumidas
- Vários índices (01, 03, 06) não têm comentário explícito de composição de chave no código lido; marcados `[INFERÊNCIA]`. Recomenda-se, antes de reescrever, rodar `DbStruct()`/consultar dicionário de dados Oracle (`USER_IND_COLUMNS`) diretamente no ambiente AIX/Oracle se disponível.

---

## HEX_RES

**Propósito de negócio:** Reserva de unidade serializada (hexa/IMEI) para um pedido específico — análogo a `ESTOQRES`, mas granular por unidade individual em vez de quantidade agregada. Também registra vínculo a operações de troca/autorização (RMA).
**Prefixo de campos:** `R`
**Chave de consulta / índice principal:** Índice 01 — `STR(REMP,1) + RFIL + STR(RPED,7) + RTAB` (reserva por pedido+tabela)
**Outros índices relevantes:**
- Índice 03 — chave = `EHEX` de `HEX_EST` (busca reserva pelo hexa da unidade) — uso comentado em `lib_wms.prg` (`DbSeek(hex_est->ehex)`), porém sempre encontrado comentado no código lido — **[INFERÊNCIA]** quanto à composição exata da chave hoje ativa.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| REMP | NUMBER(1) | Não | Empresa | índice 01 |
| RFIL | CHAR(2) | Não | Filial | índice 01 |
| RPED | NUMBER(7) | Não | Pedido | índice 01 |
| RTAB | CHAR(2) | Não | Tabela de venda | índice 01 |
| RCOD | CHAR(14) | Sim | Código do produto | grep de campo |
| RHEX | CHAR | Sim | Número hexa/serial reservado (FK para `HEX_EST.EHEX`) | `lib_m1.prg:8670` |
| RICCID | CHAR | Sim | ICCID reservado | grep de campo |
| RCLI | CHAR | Sim | Cliente | grep de campo |
| RDATA | DATE | Sim | Data da reserva | grep de campo |
| RSTATUS | CHAR | Sim | Status da reserva | grep de campo |
| RCONF | ? | Sim | Indicador de conferência | grep de campo |
| RPOS | ? | Sim | Posição | grep de campo — **[INFERÊNCIA]** |
| RORDER | ? | Sim | Ordem | grep de campo — **[INFERÊNCIA]** |
| RAUTORIZ | ? | Sim | Autorização (RMA/troca) | grep de campo |
| RLOGINAUT | CHAR | Sim | Login de quem autorizou | grep de campo |
| RIDMR | ? | Sim | ID de material de referência/RMA | grep de campo — **[INFERÊNCIA]** |
| RNFREM / RSERIEREM | NUMBER/CHAR | Sim | NF e série de remessa | grep de campo |
| RNFVF / RSERIEVF | NUMBER/CHAR | Sim | NF e série de venda futura/faturamento | grep de campo |
| REMIT | ? | Sim | Indicador de remito | grep de campo — **[INFERÊNCIA]** |
| RFILCX, RFILGQ, RFILVF | CHAR(2) | Sim | Filiais auxiliares (caixa, "GQ"?, venda futura) | grep de campo — **[INFERÊNCIA]** |
| ACAO / RACAO | ? | Sim | Ação/etapa do fluxo de reserva | grep de campo |
| LPEDM1 | LOGICAL | Sim | Indicador de pedido M1 (marketplace/parceiro?) | grep de campo — **[INFERÊNCIA]** |
| LPLANOCHIP | LOGICAL | Sim | Indicador de plano de chip vinculado | grep de campo |
| FIL_OPLOG | CHAR(2) | Sim | Filial do operador logístico | grep de campo |

### Relacionamentos
- `RHEX` → `HEX_EST.EHEX`
- `REMP+RFIL+RPED+RTAB` → pedido de venda / `FRSAID`
- `RCLI` → cliente (`FCPED`/`ADMIN`, fora de escopo)

### Rotinas .prg relevantes
- `hex_res.prg` — CRUD principal de reserva de hexa
- `lib_wms.prg` — integração WMS (vínculo hexa↔reserva↔romaneio)
- `lib_m1.prg` — integração marketplace M1 (Magalu?), reserva por hexa
- `caixa_lib.prg` — baixa de reserva no caixa/PDV
- `cor_item_uf.prg` / `cor_pedidos_sem_hex_res.prg` — correções de consistência

### Observações / Inferências assumidas
- Nome de índice 3 (busca por `hex_est->ehex`) aparece **sempre comentado** (código morto/desativado) nos 4 pontos localizados em `lib_wms.prg` — pode indicar funcionalidade desabilitada ou substituída por outra estratégia de busca. Merece validação com o time antes de reimplementar.

---

## HEX_CP

**Propósito de negócio:** Controle de compra/entrada de unidade serializada (hexa/IMEI) — contraparte de entrada de `HEX_EST`, vinculando a unidade à nota fiscal de compra/entrada e a eventual cancelamento/devolução ao fornecedor.
**Prefixo de campos:** `C`
**Chave de consulta / índice principal:** Índice 02 — chave = `CHEX` (IMEI/hexa puro) — confirmado por comentário `// chex` em `gan_89.prg:48837,49263,49769` e uso massivo em `lib_m1.prg` com `dbseek(cImei)`
**Outros índices relevantes:** Índice 01 não observado em uso ativo nos arquivos varridos — **[INFERÊNCIA]**: provavelmente `CEMP+CFIL+CNFC` (nota de compra).

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CEMP | NUMBER(1) | Não | Empresa | grep de campo |
| CFIL | CHAR(2) | Não | Filial | grep de campo |
| CCOD | CHAR(14) | Sim | Código do produto | grep de campo |
| CHEX | CHAR | Não | Hexa/IMEI da unidade — chave do índice 02 | índice 02 |
| CNFC | NUMBER | Sim | Número da nota fiscal de compra | grep de campo |
| CNFDC | NUMBER | Sim | Número da nota fiscal de devolução de compra | grep de campo |
| CDTNFDC | DATE | Sim | Data da NF de devolução de compra | grep de campo |
| CNREM | ? | Sim | Número de remessa | grep de campo — **[INFERÊNCIA]** |
| CNTC | ? | Sim | Campo não confirmado | grep de campo — **[INFERÊNCIA]** |
| CCANC | LOGICAL/CHAR | Sim | Indicador de cancelamento | grep de campo |
| CDEC | ? | Sim | Campo não confirmado | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `CHEX` → `HEX_EST.EHEX` e `HEX_RES.RHEX` (mesma unidade física)
- `CEMP+CFIL+CNFC` → nota fiscal de entrada/compra (`ERENT`, fora de escopo)

### Rotinas .prg relevantes
- `lib_m1.prg` — consulta massiva de `HEX_CP` por IMEI (validação de origem de compra em trocas/garantias)
- `gan_89.prg` — tela de gestão de compra de hexas
- `lib_wms.prg` — vínculo WMS de entrada por hexa
- `ss_gan_menu_logistica.prg` — menu de acesso ao módulo

### Observações / Inferências assumidas
- Poucos campos capturados (11), possivelmente tabela mais estreita que `HEX_EST`/`HEX_RES`. Índice 01 não confirmado por falta de uso ativo no código varrido.

---

## EST_DIA

**Propósito de negócio:** Tabela **derivada/calculada** — "fita" de saldo de estoque diário por produto/filial, reconstituída a partir de `ESTOQ` (saldo do fechamento mensal) + `EMOVIMTO` (movimentações desde o fechamento até a data alvo). É recalculada e **totalmente reescrita** todo dia por `calc_estdia.prg` (delete + insert do dia). Usada por relatórios fiscais (SPED, SINTEGRA), EDI de vendas e MRP.
**Prefixo de campos:** `E`
**Chave de consulta / índice principal:** Índice 01 — `DTOS(EDT) + STR(EEMP,1) + EFIL + ECOD` (data + empresa + filial + produto)
**Outros índices relevantes:** Nenhum outro confirmado no código varrido.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EDT | DATE | Não | Data de referência do saldo diário | `calc_estdia.prg:62,64` (chave) |
| EEMP | NUMBER(1) | Não | Empresa (hardcoded `1` no INSERT) | `calc_estdia.prg:65` |
| EFIL | CHAR(2) | Não | Filial | `calc_estdia.prg:66` |
| ECOD | CHAR(14) | Não | Código do produto (`EFAB+ECOD` concatenado na origem) | `calc_estdia.prg:67,80` |
| EQTE | NUMBER | Sim | Quantidade total em estoque na data (`SUM(saldo_inicial + movimentações)`) | `calc_estdia.prg:68` |
| EMED | NUMBER | Sim | Preço médio na data (`SUM(valor)/SUM(qtd)` quando qtd>0, senão 0) | `calc_estdia.prg:69` |
| EREPOS | NUMBER | Sim | Preço de reposição na data (mesmo cálculo de `EMED` na origem atual) | `calc_estdia.prg:70` |
| ERUA_M | NUMBER | Sim | Quantidade na rua "M" (Matriz/loja — originada de `ESTOQ.EDEMO` + `EMOVIMTO` com `MRUA='M'`) | `calc_estdia.prg:71,105` |
| ERUA_D | NUMBER | Sim | Quantidade na rua "D" (Depósito — originada de `ESTOQ.EDANIF` + `EMOVIMTO` com `MRUA='D'`) | `calc_estdia.prg:72,106` |
| EDTUCP | DATE | Sim | Data de última compra (fixado em `01/01/2012` na versão atual — placeholder) | `calc_estdia.prg:73` |
| EQTEUCP | NUMBER | Sim | Quantidade última compra (fixado em `0` na versão atual) | `calc_estdia.prg:74` |
| EFLUCP | CHAR(2) | Sim | Filial da última compra (= `EFIL` na versão atual) | `calc_estdia.prg:75` |
| EREMITO | NUMBER | Sim | Indicador/quantidade de remito (fixado em `0` na versão atual) | `calc_estdia.prg:76` |
| EQTEUCP | ver acima | | | |

### Relacionamentos
- `EEMP+EFIL+ECOD` → `ESTOQ.EEMP+EFIL+(EFAB+ECOD)` (saldo inicial, filtrado por `EFIL IN (SELECT GFILIAL FROM GANEMP)`)
- `EFIL+ECOD+EDT` (via subquery) → `EMOVIMTO.MFIL+MCOD+MDT` (movimentações entre `01/01/2012` e a data alvo)
- `EMOVIMTO.MMOV` → `ECADMOV.TCOD`, com filtro `ECADMOV.TC_EST = 0` (só entram tipos de movimento que efetivamente afetam estoque)
- `EFIL` → `GANEMP.GFILIAL` (filtro de filiais válidas)

### Rotinas .prg relevantes
- `calc_estdia.prg` — job batch principal (roda via cron, todas as filiais, data automática — dia anterior se hora < 8h)
- `calc_estdia_filial.prg` (citado no documento consolidado; nome de arquivo pode variar — verificar `docs-claude/appendix` para variantes `_filial`, `_novo`, etc.) — versão interativa por filial/data, mesma lógica de cálculo
- `edi_svendas.prg` — consome `EST_DIA` para EDI de vendas (verifica `Est_Dia->eqte > 0`)
- `gan_supply.prg` — consulta `EST_DIA` por CD e data (linha 18000)
- `sintegra.prg` / `srf_anual.prg` / `srf_anualuf.prg` / `srf_livros.prg` — relatórios fiscais (SINTEGRA/SPED) usam `EST_DIA` como base de saldo por dia
- `mrp_acu.prg` — MRP acumulado consome saldo diário
- `funcoesmastersaf.prg`, `safx_manual.prg` — SAF-X (fiscal), leitura de saldo diário

### Observações / Inferências assumidas
- **Regra de ouro documentada e validada em produção** (`_consolidado_analises_legadas.md`): usar sempre `ESTOQ.EQTE_INI` (não `EQTE_ATU`) como saldo de partida, para não duplicar as movimentações já refletidas em `EQTE_ATU`.
- A versão de `calc_estdia.prg` lida neste levantamento **já está corrigida** (usa `EQTE_INI`, tem `RTRIM`/concatenação direta sem espaços porque usa `efab||ecod` do Oracle, que não tem padding como CHAR fixo do DBF antigo — mas a documentação legada alerta que essa era uma causa de bug em versões anteriores).
- Exclusão automática de registros antigos ocorre no dia 2 de cada mês, apagando o mês anterior completo (`BOM(DATE()-3)` até `EOM(DATE()-3)-1`), condicionada a `wparam=='6'` — lógica pouco intuitiva, sinalizada como ponto de melhoria no documento consolidado.
- `EQTEUCP`, `EDTUCP`, `EREMITO`, `EFLUCP` estão com valores fixos/placeholder no `INSERT` atual — campos existem no schema mas não estão sendo alimentados com dados reais nesta versão do job.

---

## ATLOJMOV

**Propósito de negócio:** **Tabela auxiliar/temporária** de trabalho para conciliação de movimentos financeiros de caixa da loja (parece ser uma cópia de trabalho de `TLOJMOV`, usada em telas de conciliação/pendências de cartão de crédito — TCREC). Apesar do nome sugerir "movimentação de loja" (estoque), o conteúdo observado no código é **financeiro** (boletos, cartão, cliente, NF de venda vinculada ao pagamento), não estoque físico.
**Prefixo de campos:** `J`
**Chave de consulta / índice principal:** Índice 4 — mesma estrutura de `TLOJMOV` índice 4 (ver abaixo); usada em `cont_caixas.prg` e `lista_pend_tcrec.prg`
**Outros índices relevantes:** Índices 2, 3 e 6 (mesma estrutura de `TLOJMOV`)

### Campos

Idênticos aos de `TLOJMOV` (ver tabela abaixo) — `ATLOJMOV` é tratada no código como um alias temporário da mesma estrutura de `TLOJMOV` (`tb("atlojmov")` provavelmente aponta para uma cópia/snapshot da mesma tabela física ou para uma tabela espelho com o mesmo layout). Campos confirmados por grep: `JBCO, JCCLI, JCHAVESERV, JCTBSAP, JCX, JCXDT, JEMP, JFIL, JFILNF, JLANC, JNDOC, JNF, JPARC1, JPARC2, JSERIE, JTAB, JTRANS, JTRANSACAO, JUSER, JVR`.

### Relacionamentos
- Mesma estrutura/relacionamentos de `TLOJMOV` (ver abaixo)

### Rotinas .prg relevantes
- `cont_caixas.prg` — conciliação de caixas, usa `ATLOJMOV` e `TLOJMOV` lado a lado
- `lista_pend_tcrec.prg` — lista pendências de TCREC (transações de cartão de crédito recebidas), cruza `ATLOJMOV`/`TLOJMOV`
- `ganlib4.prg` — rotina de baixa/conciliação SAP, tenta `TLOJMOV` e cai para `ATLOJMOV` se a primeira não existir na sessão (`select("atlojmov") > 0`)
- `monitorlc.prg` — monitor de lançamentos de caixa

### Observações / Inferências assumidas
- **Não é uma tabela de movimentação de estoque físico.** Incluída no domínio por nomenclatura (`ATLOJMOV` ~ "arquivo temporário TLOJMOV"), mas o conteúdo real é financeiro/caixa (parcelas de cartão, boletos, contabilização SAP). Recomenda-se reclassificar para o domínio financeiro/caixa em versões futuras da documentação.
- Provável tabela auxiliar (`select("atlojmov") > 0` sugere que é opcionalmente aberta, não uma tabela sempre presente na sessão).

---

## TLOJMOV

**Propósito de negócio:** Movimentação financeira do caixa da loja — parcelas de pagamento (cartão, cheque, carnê, boleto), vinculadas a NF de venda, cliente e forma de pagamento. **Não é uma tabela de estoque físico**, apesar do nome ("T-LOJ-MOV" = "Tabela Loja Movimento"), é o razão de meios de pagamento do PDV/caixa da loja.
**Prefixo de campos:** `J` (+ `V` para um grupo de campos de totalização de venda: `VDT`, `VEMP`, `VF_CAR`, `VF_CARN`, `VF_CHQ`, `VF_DIN`, `VF_FIN`, `VVEND`)
**Chave de consulta / índice principal:** Índice 2 — usado predominantemente para busca sequencial de lançamentos por data/documento (`extratolc.prg`, `ganlib4.prg:16064`, `cor_retbolbrad.prg`)
**Outros índices relevantes:**
- Índice 3 — `DbSeek(cChave)` (composição não documentada em comentário) — usado em `libdevpedsite.prg:253`
- Índice 4 — `DbSeek(cPesquisa)` / `DbSeek("1"+filial+doc+...)` — busca por documento/pesquisa geral (`ganlib3.prg:24943`, `lib_bi.prg:14072`, `ganlib4.prg:75170`)
- Índice 6 — busca por `nChaveServ`/`cChave` (chave de serviço) — usado em `lista_pend_tcrec.prg:93`, `monitora_servicos_zerados.prg`
- Índice 7 — usado em `caixa.prg:14108`, `extratolc.prg:1360+`, `ganlib4.prg:66291` (composição não documentada)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| JEMP | NUMBER(1) | Não | Empresa | grep de campo |
| JFIL | CHAR(2) | Não | Filial | grep de campo |
| JFILNF | CHAR(2) | Sim | Filial da NF vinculada | grep de campo |
| JNF | NUMBER | Sim | Número da NF de venda | grep de campo |
| JSERIE | CHAR(2) | Sim | Série da NF | grep de campo |
| JNFSERIE | ? | Sim | Campo combinado NF+série (uso pontual) | grep de campo — **[INFERÊNCIA]** |
| JLANC | ? | Sim | Data/sequência de lançamento | grep de campo |
| JDTDOC | DATE | Sim | Data do documento | grep de campo |
| JCX | CHAR/NUMBER | Sim | Número do caixa (PDV) | grep de campo |
| JCXDT | DATE | Sim | Data do caixa | grep de campo |
| JES | CHAR(1) | Sim | Entrada/Saída (financeiro) | grep de campo |
| JVR | NUMBER | Sim | Valor da parcela/lançamento | grep de campo |
| JLIQ | NUMBER | Sim | Valor líquido | grep de campo |
| JTAB | CHAR(2) | Sim | Tabela de venda | grep de campo |
| JTRANS / JTRANSACAO | CHAR/NUMBER | Sim | Número/código da transação (cartão) | grep de campo |
| JCONTA | ? | Sim | Conta contábil/bancária | grep de campo |
| JBCO / JNBCO | CHAR/NUMBER | Sim | Código do banco / número do banco | grep de campo |
| JBOMP / JDEPBCO | ? | Sim | Campos de depósito bancário | grep de campo — **[INFERÊNCIA]** |
| JCCLI / JNCLI | CHAR/NUMBER | Sim | Código/número do cliente | grep de campo |
| JCPN | ? | Sim | Cupom/parcela número | grep de campo — **[INFERÊNCIA]** |
| JPARC1 / JPARC2 | NUMBER | Sim | Número da parcela / total de parcelas | grep de campo |
| JVENC | DATE | Sim | Vencimento da parcela | grep de campo |
| JCTBSAP / JCTBSAP2 | CHAR/LOGICAL | Sim | Flags de contabilização SAP (1ª e 2ª etapa) | grep de campo |
| JCHAVESERV | CHAR | Sim | Chave de serviço (usada no índice 6) | índice 6 |
| JDOCORIG | ? | Sim | Documento de origem | grep de campo — **[INFERÊNCIA]** |
| JDEP | ? | Sim | Depósito/repasse | grep de campo — **[INFERÊNCIA]** |
| JAGEN | ? | Sim | Agência bancária | grep de campo |
| JENC_CP | ? | Sim | Encargo de compra/CP | grep de campo — **[INFERÊNCIA]** |
| JOUTR | ? | Sim | Outros valores | grep de campo — **[INFERÊNCIA]** |
| JTX | ? | Sim | Taxa (cartão/financeira) | grep de campo — **[INFERÊNCIA]** |
| JRELDEP | ? | Sim | Relação de depósito | grep de campo — **[INFERÊNCIA]** |
| JUSER | CHAR | Sim | Usuário que lançou | grep de campo |
| BINCART | ? | Sim | BIN do cartão (identificação de bandeira) | grep de campo |
| VDT, VEMP, VVEND, VF_CAR, VF_CARN, VF_CHQ, VF_DIN, VF_FIN | DATE/NUMBER | Sim | Campos de totalização de venda por forma de pagamento (cartão, carnê, cheque, dinheiro, financeira) — possivelmente parte de uma visão agregada/relatório e não colunas físicas da tabela | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `JEMP+JFILNF+JNF+JSERIE` → `FRSAID` (nota fiscal de venda)
- `JCCLI/JNCLI` → cliente (fora de escopo)
- `JBCO/JNBCO+JCONTA` → conta bancária (fora de escopo)

### Rotinas .prg relevantes
- `caixa.prg` — PDV/fechamento de caixa, grava parcelas em `TLOJMOV`
- `extratolc.prg` — extrato de lançamentos de caixa (loja/CD)
- `ganlib4.prg` — conciliação/contabilização SAP das parcelas (baixa TCREC)
- `lista_pend_tcrec.prg` — pendências de recebimento de cartão de crédito
- `cor_retbolbrad.prg` — retorno de boleto Bradesco (baixa automática)
- `corretor_nfe.prg` — correção de vínculo NF-e ↔ parcelas de pagamento
- `monitora_servicos_zerados.prg` — monitoramento de serviços com valor zerado

### Observações / Inferências assumidas
- **Não é tabela de estoque físico**; documentada aqui apenas porque estava explicitamente listada no escopo solicitado. É o núcleo do controle financeiro de caixa/parcelas do PDV de loja.
- Muitos campos têm baixa frequência de uso e tipo não confirmável apenas por grep — marcados `[INFERÊNCIA]`.

---

## TLOJ_L

**Propósito de negócio:** Detalhe/linha de lançamento de caixa da loja — nível item (por NF/produto) do que está consolidado em `TLOJMOV`/`TLOJLANC`. Também financeiro, não estoque físico.
**Prefixo de campos:** `L`
**Chave de consulta / índice principal:** Não foi localizado `DbSetOrder` explícito nos arquivos varridos — acesso aparentemente via SQL (`isTableOracle`) ou sequencial. **[INFERÊNCIA]**

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| LEMP | NUMBER(1) | Não | Empresa | grep de campo |
| LFIL | CHAR(2) | Não | Filial | grep de campo |
| LFILNF | CHAR(2) | Sim | Filial da NF | grep de campo |
| LNF | NUMBER | Sim | Número da NF | grep de campo |
| LSERIE / LSERIEORIG | CHAR(2) | Sim | Série da NF (atual/original) | grep de campo |
| LCOD | CHAR(14) | Sim | Código do produto | grep de campo |
| LPED | NUMBER | Sim | Pedido | grep de campo |
| LTAB | CHAR(2) | Sim | Tabela de venda | grep de campo |
| LTIPO | CHAR | Sim | Tipo de lançamento | grep de campo |
| LCLI | CHAR/NUMBER | Sim | Cliente | grep de campo |
| LCPGTO | CHAR | Sim | Condição de pagamento | grep de campo |
| LVF | ? | Sim | Venda futura (flag) | grep de campo — **[INFERÊNCIA]** |
| LVR | NUMBER | Sim | Valor | grep de campo |
| LCANCEL | LOGICAL/CHAR | Sim | Indicador de cancelamento | grep de campo |
| LEMBUT_CUP | ? | Sim | Cupom embutido (promoção) | grep de campo — **[INFERÊNCIA]** |
| LCHAVESERV | CHAR | Sim | Chave de serviço | grep de campo |
| LENC_CP | ? | Sim | Encargo CP | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `LEMP+LFILNF+LNF+LSERIE` → `FRSAID`
- `LCOD` → `MAT`

### Rotinas .prg relevantes
- Não foi possível localizar arquivo com uso significativo além de referências pontuais em rotinas de caixa (mesma família de `TLOJMOV`/`TLOJLANC`)

### Observações / Inferências assumidas
- Tabela com baixa cobertura de uso no código varrido (10 ocorrências); tipos e índice principal não confirmados — recomenda-se validação adicional antes de reescrita.

---

## TLOJSDO

**Propósito de negócio:** Saldo de fechamento/abertura de caixa por loja/caixa/data — snapshot do saldo inicial e final de cada forma de pagamento (dinheiro, cheque, carnê, cartão, financeira) no fechamento de caixa diário. Financeiro, não estoque físico.
**Prefixo de campos:** `L`
**Chave de consulta / índice principal:** Índice 01 — `STR(EMP,1) + FIL + STR(CAIXA,2) + DTOS(DATA)` — confirmado em `cor_abrecx.prg:35` (`Str(nfir,1)+cFilial+Str(nCaixa,2)+Dtos(Date())`) e `mtrm_limpaflagctb.prg:39`
**Outros índices relevantes:** Nenhum outro confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| LEMP | NUMBER(1) | Não | Empresa | índice 01 |
| LFIL | CHAR(2) | Não | Filial | índice 01 |
| LCX | NUMBER(2) | Não | Número do caixa | índice 01 |
| LCXDT | DATE | Não | Data do caixa | índice 01 |
| LFECH | LOGICAL/CHAR | Sim | Indicador de fechado | grep de campo |
| LDTFECH | DATE | Sim | Data de fechamento | grep de campo |
| LHRFECH | CHAR | Sim | Hora de fechamento | grep de campo |
| LUSER | CHAR | Sim | Usuário que fechou | grep de campo |
| LSD_INI | NUMBER | Sim | Saldo inicial (fundo de caixa) | grep de campo |
| LS_DIN / LE_DIN | NUMBER | Sim | Saldo/entrada em dinheiro | grep de campo |
| LS_CHQ / LE_CHQ | NUMBER | Sim | Saldo/entrada em cheque | grep de campo |
| LS_CART / LE_CART | NUMBER | Sim | Saldo/entrada em cartão | grep de campo |
| LS_CARN / LE_CARN | NUMBER | Sim | Saldo/entrada em carnê | grep de campo |
| LS_FIN / LE_FIN | NUMBER | Sim | Saldo/entrada financeira | grep de campo |
| LS_ANT / LE_ANT | NUMBER | Sim | Saldo/entrada anterior (arrastado) | grep de campo |
| LS_DEP / LE_DEP | NUMBER | Sim | Saldo/entrada em depósito | grep de campo |
| LAD_DIN, LAD_CHQ, LAD_CART, LAD_CARN, LAD_FIN | NUMBER | Sim | Ajustes por forma de pagamento | grep de campo — **[INFERÊNCIA]** |
| LDESB_FECH | ? | Sim | Desbloqueio de fechamento | grep de campo — **[INFERÊNCIA]** |
| LCONTA | ? | Sim | Conta contábil | grep de campo |
| LCTBSAP | CHAR/LOGICAL | Sim | Flag de contabilização SAP | grep de campo |

### Relacionamentos
- `LEMP+LFIL+LCX+LCXDT` → chave própria de fechamento de caixa (não há FK direta para estoque)

### Rotinas .prg relevantes
- `cor_abrecx.prg` — abertura de caixa (verifica se já existe fechamento no dia)
- `mtrm_limpaflagctb.prg` — limpeza de flag de contabilização

### Observações / Inferências assumidas
- Confirma-se tratar-se de controle de **caixa financeiro por loja**, não de estoque. Campos de ajuste (`LAD_*`) e desbloqueio (`LDESB_FECH`) não tiveram contexto suficiente para confirmação de tipo.

---

## TLOJLANC

**Propósito de negócio:** Lançamento individual de conta a pagar/receber vinculado a movimento de loja (contraparte de `TLOJMOV` para lançamentos financeiros gerais, não necessariamente parcelas de venda). Financeiro.
**Prefixo de campos:** `L`
**Chave de consulta / índice principal:** Índice 01 — `DbSeek(trcod)` — busca por código de transação (`caixa_lib.prg:13142`); composição exata da chave não documentada em comentário — **[INFERÊNCIA]**: provável `TRCOD` (código de transação) isolado.
**Outros índices relevantes:** Nenhum outro confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| LEMP | NUMBER(1) | Não | Empresa | grep de campo |
| LFIL | CHAR(2) | Não | Filial | grep de campo |
| LFILNF | CHAR(2) | Sim | Filial da NF | grep de campo |
| LNF | NUMBER | Sim | Número da NF | grep de campo |
| LSERIE | CHAR(2) | Sim | Série | grep de campo |
| LCOD | CHAR(14) | Sim | Código do produto | grep de campo |
| LPED | NUMBER | Sim | Pedido | grep de campo |
| LTAB | CHAR(2) | Sim | Tabela de venda | grep de campo |
| LCLI | CHAR/NUMBER | Sim | Cliente | grep de campo |
| LCPGTO | CHAR | Sim | Condição de pagamento | grep de campo |
| LVR | NUMBER | Sim | Valor do lançamento | grep de campo |
| LVRAC | NUMBER | Sim | Valor acumulado | grep de campo |
| LBOMP | ? | Sim | Campo de boleto/movimento pagamento | grep de campo — **[INFERÊNCIA]** |
| LNBCO | NUMBER | Sim | Número do banco | grep de campo |
| LENC_CP / LENC_AC | ? | Sim | Encargo CP / encargo acréscimo | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `LEMP+LFILNF+LNF+LSERIE` → `FRSAID`

### Rotinas .prg relevantes
- `caixa_lib.prg` — geração/baixa de lançamento por `trcod`

### Observações / Inferências assumidas
- Tabela com apenas 7 ocorrências no grep — cobertura de código baixa; recomenda-se confirmação adicional de estrutura de índice antes de reescrita.

---

## WMSPREROM

**Propósito de negócio:** Cabeçalho de romaneio de pré-separação WMS — controla o ciclo de vida (envio ao WMS → conferência → confirmação → retorno → eventual cancelamento) de um romaneio de separação de mercadorias por filial.
**Prefixo de campos:** nenhum prefixo fixo de letra única — campos com nome completo (`EMPRESA`, `FILIAL`, `PREROM`, `ROMANEIO`, etc.)
**Chave de consulta / índice principal:** Índice 01 — `STR(EMPRESA,1) + FILIAL + STR(PREROM, ...)` (confirmado em `gan_1.prg:47439`: `str(nfir) + ffir + str(nz)`, e `hex_res_wms.prg:2005`: `str(nEmpWms,1)+cFilWms+str(nNotaVf,6)`)
**Outros índices relevantes:** Nenhum outro confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | NUMBER(1) | Não | Empresa | índice 01 |
| FILIAL | CHAR(2) | Não | Filial | índice 01 |
| PREROM | NUMBER | Não | Número da pré-separação/romaneio | índice 01 |
| ROMANEIO | ? | Sim | Número do romaneio definitivo (pode diferir de `PREROM`) | grep de campo |
| TIPOREG | CHAR | Sim | Tipo de registro | grep de campo |
| ARQ_GER | CHAR | Sim | Nome do arquivo gerado (interface WMS) | grep de campo |
| DTENVIO / HRENVIO | DATE/CHAR | Sim | Data/hora de envio ao WMS | grep de campo |
| DTCONFER / HRCONFER | DATE/CHAR | Sim | Data/hora de conferência | grep de campo |
| DTCONFIR / HRCONFIR | DATE/CHAR | Sim | Data/hora de confirmação | grep de campo |
| DTRETOR / HRRETOR | DATE/CHAR | Sim | Data/hora de retorno do WMS | grep de campo |
| DTCANCEL / HRCANCEL | DATE/CHAR | Sim | Data/hora de cancelamento | grep de campo |

### Relacionamentos
- `EMPRESA+FILIAL+PREROM` → `WMSPREROMCP.EMPRESA+FILIAL+PREROM` (itens do romaneio) e `WMSPREROMNF.EMPRESA+FILIAL+PREROM` (notas vinculadas ao romaneio)

### Rotinas .prg relevantes
- `hex_res_wms.prg` — vínculo de hexa/reserva ao romaneio WMS
- `lib_wms.prg` — motor de integração WMS (envio/retorno de romaneios)
- `gan_1.prg` — consulta/gestão de pré-romaneio

### Observações / Inferências assumidas
- Ciclo de vida do romaneio inferido pelos nomes dos campos de data/hora (envio→conferência→confirmação→retorno/cancelamento); não há documentação textual explícita no código confirmando a ordem exata.

---

## WMSPREROMCP

**Propósito de negócio:** Itens (composição) do romaneio de pré-separação — um registro por produto/rua dentro de um romaneio, com as diferentes etapas de quantidade (solicitada, separada, conferida, oficial, efetiva).
**Prefixo de campos:** nenhum prefixo fixo
**Chave de consulta / índice principal:** Não foi localizado `DbSetOrder` explícito nos arquivos varridos (a tabela é referenciada apenas 4 vezes no grep de alias, sem instrução de índice capturada) — acesso provavelmente por `DbAppend`/varredura sequencial dentro do mesmo processo que grava `WMSPREROM`. **[INFERÊNCIA]**

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | NUMBER(1) | Não | Empresa | grep de campo |
| FILIAL | CHAR(2) | Não | Filial | grep de campo |
| PREROM | NUMBER | Não | Número do romaneio (FK) | grep de campo |
| PRODUTO | CHAR(14) | Sim | Código do produto | grep de campo |
| RUA | CHAR | Sim | Rua de separação | grep de campo |
| QTDSOLIC | NUMBER | Sim | Quantidade solicitada | grep de campo |
| QTDSEPAR | NUMBER | Sim | Quantidade separada | grep de campo |
| QTDCONFER | NUMBER | Sim | Quantidade conferida | grep de campo |
| QTDOFICIAL | NUMBER | Sim | Quantidade oficial (após ajuste) | grep de campo |
| QTDEFETIVA | NUMBER | Sim | Quantidade efetivamente processada | grep de campo |

### Relacionamentos
- `EMPRESA+FILIAL+PREROM` → `WMSPREROM.EMPRESA+FILIAL+PREROM`
- `PRODUTO` → `MAT`/`ESTOQ`

### Rotinas .prg relevantes
- `lib_wms.prg` — geração e conferência dos itens do romaneio

### Observações / Inferências assumidas
- Cobertura de código muito baixa (4 ocorrências); nenhuma instrução de índice foi capturada — recomenda-se validação direta no ambiente antes de reescrita.

---

## WMSPREROMNF

**Propósito de negócio:** Vínculo entre o romaneio de pré-separação e as notas fiscais de venda cujos itens compõem aquele romaneio — permite rastrear quais NFs foram atendidas por qual romaneio/rua e a quantidade conferida por NF/produto.
**Prefixo de campos:** nenhum prefixo fixo
**Chave de consulta / índice principal:** Índice 02 — `STR(EMPRESA,1) + FILIAL + STR(PREROM,6) + STR(NF,6)` (confirmado em `lib_wms.prg:702,1630,5696`)
**Outros índices relevantes:** Nenhum outro confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | NUMBER(1) | Não | Empresa | índice 02 |
| FILIAL | CHAR(2) | Não | Filial | índice 02 |
| PREROM | NUMBER(6) | Não | Número do romaneio | índice 02 |
| NF | NUMBER(6) | Não | Número da nota fiscal | índice 02 |
| SERIE | CHAR(2) | Sim | Série da NF | grep de campo |
| ORDEM | NUMBER | Sim | Ordem do item dentro do romaneio/NF | grep de campo |
| PRODUTO | CHAR(14) | Sim | Código do produto | grep de campo |
| RUA | CHAR | Sim | Rua de separação | grep de campo |
| QTDPROD | NUMBER | Sim | Quantidade do produto no romaneio | grep de campo |
| QTDITEMNF | NUMBER | Sim | Quantidade do item na NF | grep de campo |
| QTDCONF | NUMBER | Sim | Quantidade conferida | grep de campo |
| EXCLUIR | LOGICAL/CHAR | Sim | Indicador de exclusão/desconsiderar registro | `lib_wms.prg:702` (`,wmspreromnf->excluir` como parâmetro de soft-seek) |

### Relacionamentos
- `EMPRESA+FILIAL+PREROM` → `WMSPREROM.EMPRESA+FILIAL+PREROM`
- `EMPRESA+FILIAL+NF+SERIE` → `FRSAID.SEMP+SFIL+SNUMDOC+SSERIE`

### Rotinas .prg relevantes
- `lib_wms.prg` — geração/conferência do vínculo romaneio↔NF (múltiplos pontos: envio ao WMS, retorno, conferência)

### Observações / Inferências assumidas
- `DbSetOrder(norder)` dinâmico encontrado em `gan_1.prg:91203` sem valor literal capturável por grep — pode haver mais de uma ordem em uso além da 02, não totalmente mapeada.

---

## TRANSFEXT

**Propósito de negócio:** Tabela de **parâmetros** de transferência **externa** entre filiais — prazos (dias de coleta, transporte, entrega, recebimento, útil) e transportadora/hora de corte por par origem-destino. Não é uma tabela transacional de movimentação, e sim uma tabela de regras/SLA usada para calcular datas previstas de transferência.
**Prefixo de campos:** nenhum (nomes completos em CamelCase)
**Chave de consulta / índice principal:** Não há `DbSetOrder` nativo — o código lê a tabela inteira via `SqlParse()` para um DBF temporário e cria um índice local em memória: `Index On FilOrigem+FilDestino To T001` (`ganlib3.prg:73611` e equivalente em `ganlib3_new/old`).
**Outros índices relevantes:** Nenhum.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| FilOrigem | CHAR(2) | Não | Filial de origem da transferência | `ganlib3.prg:73580,73595` |
| FilDestino | CHAR(2) | Não | Filial de destino da transferência | `ganlib3.prg:73596` |
| DiasColeta | NUMBER | Sim | Dias para coleta | `ganlib3.prg:73597` |
| DiasTransf | NUMBER(2) | Sim | Dias de transporte | `ganlib3.prg:73598` |
| DiasEntreg | NUMBER(2) | Sim | Dias para entrega | `ganlib3.prg:73599` |
| DiasRecebe | NUMBER | Sim | Dias para recebimento/conferência | `ganlib3.prg:73600` |
| DiasUtil | NUMBER | Sim | Indicador se os dias são úteis (ou quantidade de dias úteis) | `ganlib3.prg:73601` |
| horacorte | CHAR/NUMBER | Sim | Horário de corte para despacho no mesmo dia | `ganlib3.prg:73603` |
| transp | CHAR | Sim | Transportadora responsável | `ganlib3.prg:73604` |

### Relacionamentos
- `FilOrigem`/`FilDestino` → `GANEMP.GFILIAL` (filiais/CDs)
- Usada para calcular prazos previstos de transferências físicas registradas em `EMOVIMTO` (tipo de movimento de transferência, via `MMOV`/`ECADMOV`)

### Rotinas .prg relevantes
- `ganlib3.prg` / `ganlib3_new.prg` / `ganlib3_old.prg` / `ganlib3_old_090926.prg` — cadastro/manutenção de SLA de transferência externa (`edita_transfExterna`)

### Observações / Inferências assumidas
- Nome "externa" sugere transferência entre empresas/operador logístico externo, em contraste com `TRANSFINT` (interna, mesma malha/empresa) — inferido pelo nome e pela simetria de campos, não há comentário explícito confirmando a distinção exata. **[INFERÊNCIA]**

---

## TRANSFINT

**Propósito de negócio:** Tabela de **parâmetros** de transferência **interna** entre filiais/CDs da mesma malha — mesmo propósito e estrutura de `TRANSFEXT`, mas sem os campos de transportadora/hora de corte (sugerindo transferências operadas com frota própria/malha interna, sem necessidade de transportadora terceirizada).
**Prefixo de campos:** nenhum (nomes completos em CamelCase)
**Chave de consulta / índice principal:** Mesmo padrão de `TRANSFEXT` — sem `DbSetOrder` nativo, indexação local em memória após `SqlParse()` (`ganlib3.prg:70562+`).
**Outros índices relevantes:** Nenhum.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| FilOrigem | CHAR(2) | Não | Filial de origem | `ganlib3.prg:70562` |
| FilDestino | CHAR(2) | Não | Filial de destino | grep de campo |
| DiasColeta | NUMBER | Sim | Dias para coleta | grep de campo |
| DiasTransf | NUMBER(2) | Sim | Dias de transporte | grep de campo |
| DiasEntreg | NUMBER(2) | Sim | Dias para entrega | grep de campo |
| DiasRecebe | NUMBER | Sim | Dias para recebimento | grep de campo |
| DiasUtil | NUMBER | Sim | Indicador de dias úteis | grep de campo |

### Relacionamentos
- `FilOrigem`/`FilDestino` → `GANEMP.GFILIAL`

### Rotinas .prg relevantes
- `ganlib3.prg` / `ganlib3_new.prg` / `ganlib3_old.prg` / `ganlib3_old_090926.prg` — cadastro/manutenção de SLA de transferência interna (`edita_transfInterna`, função espelho da externa)

### Observações / Inferências assumidas
- Estrutura idêntica a `TRANSFEXT` menos `horacorte`/`transp` — **[INFERÊNCIA]** de que a ausência desses campos é proposital (não confirmado por comentário).

---

## EINV

**Propósito de negócio:** Etiqueta/item de inventário físico (contagem de estoque) — um registro por etiqueta contada, com as diferentes leituras/aprovações do processo de inventário (1ª, 2ª, 3ª contagem/aprovação) e o ajuste final aplicado ao estoque.
**Prefixo de campos:** `Q`
**Chave de consulta / índice principal:** Índice 01 — `STR(QEMP,1) + QFIL + DTOS(QDT) + STR(QNUM,6)` (busca por etiqueta específica; comentário em `gan_1.prg:67767`: `//str(qemp,1)+qfil+dtos(qdt)+str(qnum,6)`)
**Outros índices relevantes:**
- Índice 02 — `STR(QEMP,1) + QFIL + DTOS(QDT) + QCOD` — busca por produto dentro do inventário do dia (`gan_wms.prg:1873,1957`)

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| QEMP | NUMBER(1) | Não | Empresa | índice 01 |
| QFIL | CHAR(2) | Não | Filial | índice 01 |
| QDT | DATE | Não | Data do inventário | índice 01/02 |
| QNUM | NUMBER(6) | Sim | Número da etiqueta de inventário | índice 01 |
| QCOD | CHAR(14) | Sim | Código do produto contado | índice 02 |
| QPROD | CHAR | Sim | Código curto do produto (`MAT->MPROD`) | grep de campo |
| QLINHA | CHAR(2) | Sim | Linha do produto | grep de campo |
| QBOX | CHAR | Sim | Box/localização onde foi contado | grep de campo |
| QRUA | CHAR | Sim | Rua onde foi contado | grep de campo |
| QLANC | ? | Sim | Data/hora de lançamento da contagem | grep de campo — **[INFERÊNCIA]** |
| QQTE1 | NUMBER | Sim | Quantidade da 1ª contagem | grep de campo |
| QQTE2 | NUMBER | Sim | Quantidade da 2ª contagem | grep de campo |
| QQTEOF | NUMBER | Sim | Quantidade oficial (aprovada) | grep de campo |
| QQTEOF_ORI | NUMBER | Sim | Quantidade oficial original (antes de ajuste manual) | grep de campo |
| QAJUSTE | NUMBER | Sim | Quantidade de ajuste aplicado ao estoque | grep de campo |
| QNFPEND | NUMBER | Sim | Quantidade em NF pendente considerada no inventário | grep de campo |
| QESTOQ | NUMBER | Sim | Quantidade em estoque no momento da contagem (referência de sistema, para comparação com a contagem física) | grep de campo |
| QREPOS | NUMBER | Sim | Preço de reposição na data | grep de campo |
| QAPROV, QAPROV1, QAPROV2, QAPROV3 | LOGICAL/CHAR | Sim | Flags de aprovação (etapas 1/2/3 do workflow de inventário) | grep de campo |
| QDTAP / QDTAP3 | DATE | Sim | Data de aprovação (1ª e 3ª etapa) | grep de campo |
| QFLAG1 / QFLAG2 / QFLAG3 | CHAR | Sim | Flags de controle do fluxo de inventário | grep de campo |
| QJUST | CHAR | Sim | Justificativa (texto) de divergência | grep de campo |
| QOBS | CHAR | Sim | Observação | grep de campo |
| MDESC, MLINHA, MPROD | (campos de `MAT` acessados via mesma área de trabalho/join) | Sim | Descrição/linha/produto — provavelmente resultado de `JOIN`/relação com `MAT`, não colunas físicas de `EINV` | **[INFERÊNCIA]** |
| JDESC | ? | Sim | Descrição (contexto não determinado) | grep de campo — **[INFERÊNCIA]** |

### Relacionamentos
- `QEMP+QFIL+QCOD` → `ESTOQ.EEMP+EFIL+(EFAB+ECOD)`
- `QEMP+QFIL` → parâmetros de inventário em `EINV_PAR` (tabela de parâmetros do inventário — mencionada como `einv_par` no código, fora do escopo desta lista mas claramente relacionada: `PEMP`, `PFIL`, `PDT_IN`)

### Rotinas .prg relevantes
- `gan_1.prg` — consulta e aprovação de etiquetas de inventário (índice 01)
- `gan_wms.prg` — inventário via WMS, busca por produto+data (índice 02), "Regime Especial Fase 2 - Inventário"

### Observações / Inferências assumidas
- Campos `MDESC/MLINHA/MPROD` aparecem com alias `einv->` no grep, mas semanticamente pertencem a `MAT` — provável resultado de uma `SELECT ... JOIN` materializada na mesma área de trabalho, não colunas nativas de `EINV`. Necessita confirmação.
- Tabela `EINV_PAR` (parâmetros do inventário: filial, data de início) é claramente relacionada mas não estava na lista de tabelas deste domínio — mencionada aqui apenas como referência de relacionamento.

---

## EGRPMAT

**Propósito de negócio:** Cadastro de dados fiscais complementares por produto — GTIN/EAN, NCM, CEST e descrição fiscal — usado na emissão de NF-e/NFC-e quando o cadastro principal de produto (`MAT`) não tem esses dados ou quando é necessário um dado fiscal alternativo por "grupo de material". Não é uma tabela de movimentação; é cadastro/parametrização usada nas rotinas de emissão fiscal que também mexem em estoque.
**Prefixo de campos:** `E`
**Chave de consulta / índice principal:** Índice 01 — chave = `EID`, um código de produto **numérico convertido para string e alinhado à esquerda em 18 posições** (`PadL(AllTrim(Str(val(cProd))),18)`) — usado tanto para busca por código de produto quanto por `RSCODAUX` de `FRSCOMP` (código auxiliar/GTIN)
**Outros índices relevantes:** Nenhum outro confirmado.

### Campos

| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EID | CHAR(18) | Não | Identificador/código do produto (numérico, alinhado à esquerda, padding até 18) — chave do índice 01 | `ganlib3.prg:21655-21656,23799-23800` |
| EEAN | CHAR | Sim | Código de barras GTIN/EAN do produto | `ganlib3.prg:21657` |
| ENCM | CHAR(8) | Sim | Código NCM fiscal | `ganlib3.prg:21658` |
| ECEST | CHAR | Sim | Código CEST (Substituição Tributária) | `ganlib3.prg:21659` |
| EDESCR | CHAR | Sim | Descrição fiscal do produto (usada em notas quando a descrição padrão de `MAT` não se aplica, ex. nota de complemento de valor) | `ganlib3.prg:21658, 23805` |
| EUNC | CHAR | Sim | Unidade comercial (unidade de venda fiscal) | grep de campo |
| EDATA | DATE | Sim | Data de cadastro/alteração | grep de campo |
| EHORA | CHAR | Sim | Hora de cadastro/alteração | grep de campo |
| EUSUARIO | CHAR | Sim | Usuário responsável pelo cadastro | grep de campo |

### Relacionamentos
- `EID` → `MAT.MPROD` (código numérico do produto) ou `FRSCOMP.RSCODAUX` (código auxiliar/GTIN do item de venda)

### Rotinas .prg relevantes
- `ganlib3.prg` / `ganlib3_new.prg` / `ganlib3_old.prg` / `ganlib3_old_090926.prg` — montagem dos dados fiscais do item para emissão de NF-e/NFC-e (busca `EGRPMAT` quando `!lEcadMat`, com fallback para `EFHPROD` quando `lEcadMat`)
- `extracao_robo.prg` — extração/robô fiscal, usa `EGRPMAT` para complementar dados de NCM/EAN
- `jrg_monitornfe.prg` — monitor de NF-e, consulta `EGRPMAT` para validação fiscal

### Observações / Inferências assumidas
- Existe uma tabela alternativa `EFHPROD` usada quando a flag `lEcadMat` está ativa (`efhprod->hcest` para CEST) — sugere que `EGRPMAT` é o cadastro fiscal "legado" e `EFHPROD` um cadastro mais novo/alternativo, convivendo no mesmo fluxo. Não documentado aqui por estar fora do escopo de tabelas solicitado.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    ESTOQ ||--o{ EMOVIMTO : "saldo_inicial + movimentacoes"
    ESTOQ ||--o{ EST_DIA : "origem_saldo_fechamento"
    EMOVIMTO ||--o{ EST_DIA : "origem_movimentacoes_pos_fechamento"
    EMOVIMTO }o--|| ECADMOV : "MMOV = TCOD (tipo de movimento)"
    ESTOQ ||--o{ ESTOQRES : "reserva_de_quantidade"
    ESTOQ ||--o{ HEX_EST : "unidade_serializada_do_produto"
    HEX_EST ||--o{ HEX_RES : "reserva_de_unidade_hexa"
    HEX_EST ||--o{ HEX_CP : "origem_de_compra_da_unidade"
    HEX_RES }o--|| HEX_EST : "RHEX = EHEX"
    HEX_CP }o--|| HEX_EST : "CHEX = EHEX"
    ESTOQ ||--o{ EINV : "contagem_de_inventario"
    WMSPREROM ||--o{ WMSPREROMCP : "itens_do_romaneio"
    WMSPREROM ||--o{ WMSPREROMNF : "notas_vinculadas_ao_romaneio"
    EMOVIMTO }o--|| EGRPMAT : "MCOD ~ EID (dados fiscais complementares)"
    EMOVREB }o--|| EMOVCEL : "rebate_detalhe_x_rebate_cabecalho (mesma chave doc+produto)"
    EMOVREB }o--|| EMOVREBTOT : "consolidacao_por_ECODRETR"
    TLOJMOV ||--o{ TLOJ_L : "cabecalho_x_item_financeiro"
    TLOJMOV ||--o{ TLOJLANC : "lancamentos_relacionados"
    TLOJMOV }o--|| TLOJSDO : "fechamento_de_caixa_do_dia"
    ATLOJMOV ||--|| TLOJMOV : "tabela_auxiliar_espelho"
    TRANSFEXT }o--o{ EMOVIMTO : "parametro_SLA_x_transferencia_fisica (inferido)"
    TRANSFINT }o--o{ EMOVIMTO : "parametro_SLA_x_transferencia_fisica (inferido)"

    ESTOQ {
        NUMBER EEMP PK
        CHAR EFIL PK
        CHAR EFAB PK
        CHAR ECOD PK
        NUMBER EQTE_INI
        NUMBER EQTE_ATU
        NUMBER EMED_INI
        NUMBER EMED_ATU
        NUMBER EDEMO
        NUMBER EDANIF
        NUMBER BLOQ1
        NUMBER BLOQ2
        NUMBER NFPEND
    }
    EMOVIMTO {
        NUMBER MEMP PK
        CHAR MFIL PK
        CHAR MCOD PK
        DATE MDT PK
        CHAR MMOV
        NUMBER MDOCN
        NUMBER MQTE
        NUMBER MVAL
        CHAR MFUNC
        CHAR MRUA
    }
    EST_DIA {
        DATE EDT PK
        NUMBER EEMP PK
        CHAR EFIL PK
        CHAR ECOD PK
        NUMBER EQTE
        NUMBER EMED
        NUMBER ERUA_M
        NUMBER ERUA_D
    }
    ESTOQRES {
        NUMBER REMP PK
        CHAR RFIL PK
        NUMBER RPED PK
        CHAR RTAB PK
        CHAR RCOD PK
        NUMBER RQTE
    }
    HEX_EST {
        NUMBER EEMP PK
        CHAR EFIL PK
        CHAR EHEX PK
        NUMBER ENFV
        NUMBER ENFTS
        NUMBER EPED
    }
    HEX_RES {
        NUMBER REMP PK
        CHAR RFIL PK
        NUMBER RPED PK
        CHAR RTAB PK
        CHAR RHEX FK
    }
    HEX_CP {
        NUMBER CEMP
        CHAR CFIL
        CHAR CHEX PK
        NUMBER CNFC
    }
    WMSPREROM {
        NUMBER EMPRESA PK
        CHAR FILIAL PK
        NUMBER PREROM PK
    }
    WMSPREROMCP {
        NUMBER EMPRESA PK
        CHAR FILIAL PK
        NUMBER PREROM FK
        CHAR PRODUTO PK
    }
    WMSPREROMNF {
        NUMBER EMPRESA PK
        CHAR FILIAL PK
        NUMBER PREROM FK
        NUMBER NF PK
    }
    EINV {
        NUMBER QEMP PK
        CHAR QFIL PK
        DATE QDT PK
        NUMBER QNUM PK
        CHAR QCOD
    }
    EGRPMAT {
        CHAR EID PK
        CHAR EEAN
        CHAR ENCM
        CHAR ECEST
    }
    TLOJMOV {
        NUMBER JEMP PK
        CHAR JFIL PK
        NUMBER JNF
        NUMBER JVR
    }
    TLOJSDO {
        NUMBER LEMP PK
        CHAR LFIL PK
        NUMBER LCX PK
        DATE LCXDT PK
    }
    EMOVCEL {
        NUMBER MEMP PK
        CHAR MFIL PK
        NUMBER MDOCTO PK
        CHAR MSERIE PK
        CHAR MSTATUS
    }
    EMOVREB {
        NUMBER MEMP PK
        CHAR MFIL PK
        NUMBER MDOCTO PK
        CHAR MCODPRO PK
    }
    EMOVREBTOT {
        NUMBER MCODRETR PK
    }
    TRANSFEXT {
        CHAR FilOrigem PK
        CHAR FilDestino PK
        NUMBER DiasTransf
    }
    TRANSFINT {
        CHAR FilOrigem PK
        CHAR FilDestino PK
        NUMBER DiasTransf
    }
```
