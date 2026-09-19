# Domínio: Financeiro — Boletos, Contas a Pagar, Contabilidade e Ocorrências

> Reconstrução de esquema a partir do uso no código-fonte xHarbour/Harbour do sistema GAN (varejo, provável Fast Shop).
> Não foi localizada nenhuma DDL nem menção às tabelas deste domínio no arquivo consolidado de análises legadas
> (`docs-claude/appendix/_consolidado_analises_legadas.md` — grep por `jcomp`, `jndeb`, `jcadoc`, `jcadocp`,
> `retbolbrad`, `blboletim`, `blboletims`, `flibcred`, `fp_ocorr`, `entlib`, `epend` não retornou ocorrências reais,
> apenas falsos positivos da palavra "depend..."). Todo o conteúdo abaixo foi reconstruído por grep exaustivo em
> `*.prg` (1436 arquivos na raiz de `PROBLEMASEMELHORIAS\gan2`), leitura de trechos de código e análise de
> `DbSetOrder`/`DbSeek`/`ALIAS->CAMPO`.

**Nota de escopo importante:** as tabelas `JCOMP`, `JCADOC` e `JCADOCP` são, pelo uso real no código, tabelas de
**Pedido de Compra** (módulo de Compras/Suprimentos — cabeçalho e itens de Ordem de Compra ao fornecedor), não
tabelas de boletos bancários. Foram incluídas neste domínio porque alimentam diretamente processos financeiros
(gatilho para Notas de Débito, liberação de NF de entrada/pagamento a fornecedor, mala direta de aprovação de
pedidos). Da mesma forma, `BLBOLETIM`/`BLBOLETIMS` **não são boletos bancários** — são tabelas de **Boletim de
Avaliação/Desempenho** de vendedores e colaboradores (notas por indicador, mês a mês), homônimo de "boleto". Essas
divergências de nomenclatura em relação ao nome do documento (que junta "boletos, contas a pagar, contabilidade e
ocorrências") estão documentadas explicitamente em cada seção abaixo para não induzir erro em quem for reescrever o
sistema.

---

## JCOMP
**Propósito de negócio:** Itens (linhas) do Pedido de Compra ao fornecedor — quantidade pedida, quantidade recebida
por parcela/entrega, quantidade cancelada, preço, tributos (ICMS/IPI), frete rateado, condição de pagamento e datas
de previsão/recebimento. É a tabela "filha" de `JCADOC` (cabeçalho do pedido). Usada extensivamente pelos módulos de
Compras, EDI (importação/faturamento eletrônico de pedidos), expiração automática de pedidos vencidos e cálculo de
OTB (Open To Buy).
**Prefixo de campos:** `P` (herdado do layout clássico Clipper de "Pedido").
**Chave de consulta / índice principal:** Ordem 1 = `PEMP(1) + PPED(6)` (empresa + número do pedido) — usada em
`DbSetOrder(1), DbSeek(Str(nEmp,1)+Str(nPed,6))`. Há também busca direta por `PCOD` (código do produto) dentro do
pedido corrente (ex.: `JCOMP->(DbSeek("1"+cCodProd))`), sugerindo uma 2ª ordem por produto (índice `jcomp2` citado em
comentário `//use jcomp in 0 index jcomp1,jcomp2`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PEMP | NUMBER(1) | Não | Código da empresa | `Str(nfir,1)` em todos os DbSeek |
| PPED | NUMBER(6) | Não | Número do pedido de compra (FK para JCADOC.OCPED) | `Str(nNumPed,6)` |
| PCOD | CHAR (N não confirmada) | Não | Código do produto (item do pedido) | `dbseek("1"+cCodProd)`; FK para tabela de produto (ECADMAT/MAT) |
| PUNC | CHAR | Sim | Unidade de compra do item | `pcod+punc` (índice composto) [INFERÊNCIA] |
| PQTE | NUMBER (precisão não confirmada) | Sim | Quantidade pedida | `jcomp->pqte with tmp2->pqte` |
| PQTERE C (PQTEREC) | — | — | ver `PQTEREC1..5` abaixo | |
| PQTEREC1..PQTEREC5 | NUMBER | Sim | Quantidade recebida por parcela/entrega (até 5 parcelas) | uso literal dos nomes de campo |
| PQTELOC / PQTELOC1..5 | NUMBER | Sim | Quantidade por local/filial de destino (até 5 locais) | uso literal |
| PLOC / PLOC1..5 / PLOCI | CHAR | Sim | Código do local/filial de destino (até 5) | uso literal |
| PQTECANC1 | NUMBER | Sim | Quantidade cancelada (parcela 1) | uso literal |
| PQTEEXP1 | NUMBER | Sim | Quantidade expirada/vencida (parcela 1), usada por `expirar_pedidos.prg` | uso literal |
| PDT_BASE | DATE | Sim | Data-base para cálculo de encargos/vencimento | `if(jcomp->pdt_base>dt,...)` em `cor_entr_oc.prg` |
| PDT_EDI | DATE | Sim | Data de negociação/registro via EDI | uso literal |
| PHR_EDI | CHAR (hora "HH:MM:SS") | Sim | Hora do registro EDI | uso literal |
| PDTEXP | DATE | Sim | Data de expiração do item | uso literal |
| PDTPREV | DATE | Sim | Data prevista de entrega/recebimento | `jcomp->pdtprev >= dDtProc`; gravado a partir de `EDIDISP->DDTNEG+1` |
| PDTULTREC | DATE | Sim | Data do último recebimento (parcial) | `dUltRec := (jcomp->pdtultrec + nQtd_Dias)` em `expirar_pedidos.prg` |
| PCPGTO | CHAR | Sim | Código da condição de pagamento (lookup, exibido com `gdesc`) | `av1[ix]=(cAliasJComp)->pcpgto+"="+gdesc` |
| PALIQICM | NUMBER(5,2 não confirmada) | Sim | Alíquota de ICMS do item | uso literal [INFERÊNCIA] |
| PALIQIPI | NUMBER(5,2 não confirmada) | Sim | Alíquota de IPI do item | uso literal [INFERÊNCIA] |
| PMERC | NUMBER(15,2 não confirmada) | Sim | Valor de mercadoria do item | uso literal [INFERÊNCIA] |
| PMERCLIQ | NUMBER(15,2 não confirmada) | Sim | Valor líquido de mercadoria (após desconto) | uso literal [INFERÊNCIA] |
| PVRDESC | NUMBER(15,2 não confirmada) | Sim | Valor de desconto | uso literal [INFERÊNCIA] |
| PPR_FOR | NUMBER(15,4 não confirmada) | Sim | Preço do fornecedor (custo de compra) | uso literal [INFERÊNCIA] |
| PFRET | NUMBER(15,2 não confirmada) | Sim | Valor de frete rateado no item | uso literal [INFERÊNCIA] |
| PTX | NUMBER | Sim | Taxa (percentual, ex. taxa financeira/reajuste) | uso literal [INFERÊNCIA] |
| PORDER | NUMBER | Sim | Ordem/sequência de exibição do item no pedido (`ORDER BY porder`) | `consulta_entrada.prg` |
| PPEDFL | NUMBER(2) | Sim | Folha do pedido (fracionamento de pedidos grandes) | `strzero((cAliasJComp)->ppedfl,2)+"/"+strzero(jcadoc->octfl,2)` |
| PPEDSEQ | NUMBER | Sim | Sequência do item dentro da folha do pedido | uso literal [INFERÊNCIA] |
| PAUTOR | CHAR/LOGICAL | Sim | Indicador de autorização do item | uso literal [INFERÊNCIA] |
| PATEND | LOGICAL | Sim | Indicador de atendimento (pedido atendido) | uso literal [INFERÊNCIA] |
| PUSAR | LOGICAL/CHAR | Sim | Flag de uso/considerar item | uso literal [INFERÊNCIA] |
| PEXTREMA | CHAR("S"/"N") | Sim | Flag de "situação extrema" (pedido/item especial, foge da regra normal de OTB) | análogo a `JCADOC.OEXTREMA` |
| PGTIN14 | CHAR(14) | Sim | Código de barras GTIN-14 do produto | uso literal |
| SR_RECNO | NUMBER | Não | Chave técnica surrogate (RECNO) criada na migração DBF→Oracle (RFS36907) | `Str(sr_recno,8)` em várias rotinas |
| VV_PLOC | CHAR | Sim | Variável/campo auxiliar de local (uso pontual) | uso literal [INFERÊNCIA — pode ser campo de variável de memória e não campo de tabela] |

### Relacionamentos
- PEMP + PPED → JCADOC.OCEMP + JCADOC.OCPED — item pertence ao cabeçalho do pedido de compra
- PCOD → ECADMAT/MAT.CÓDIGO (cadastro de produto) — `mat->(DbSetOrder(1), DbSeek(jcomp->pcod))`
- PCPGTO → tabela de condições de pagamento (lookup "gdesc")
- PPEDFL relaciona-se com JCADOC.OCTFL (total de folhas do pedido)

### Rotinas .prg relevantes
- `edifat.prg` — Faturamento/negociação EDI de pedidos: atualiza `PQTE`, `PDTPREV` e grava/seek em `JCADOC`/`JCOMP`
- `ediimp.prg` — Importação EDI de pedidos de compra, grava `PDTPREV` a partir da negociação (`EDIDISP`)
- `expirar_pedidos.prg` — Rotina batch que expira itens de pedido vencidos com base em `PDTULTREC`/`PDTEXP`
- `cor_entr_oc.prg` / `cor_est_oc.prg` / `cor_oc.prg` — Correção manual de itens/entrada de ordem de compra
- `encargos.prg` — Cálculo de encargos financeiros sobre pedidos de compra (usa alias `jcomp`/`ajcomp`)
- `estoqmin.prg` / `calcula_otb.prg` — Cálculo de estoque mínimo e Open-to-Buy usando `PQTE`/`PDTPREV`
- `gan_467.prg` — Rotina monolítica de manutenção/aprovação de pedidos de compra (contém grande parte da lógica de OC)
- `cpmail.prg` / `cpmail2.prg` — Envio de e-mail de acompanhamento de pedidos de compra

### Observações / Inferências assumidas
- Tabela migrada de DBF para Oracle sob o projeto **RFS36907**; código convive com `IsTableOracle("jcomp")` para
  decidir entre acesso DBF nativo e SQL via `Query()`.
- Muitas rotinas criam uma cópia temporária de estrutura idêntica (`DbStruct()` + `DbCreate`) chamada `tmp2`/`TempJComp`
  para processamento em lote — não é uma tabela de negócio nova, apenas uma cópia de trabalho de `JCOMP`.
- Precisões numéricas (NUMBER(p,s)) não confirmadas por não haver DDL; poderiam ser confirmadas com `DbStruct()` em
  ambiente de produção.

---

## JCADOC
**Propósito de negócio:** Cabeçalho do Pedido de Compra ao fornecedor (Ordem de Compra — "OC"). Contém fornecedor,
datas, status de aprovação (inclusive aprovação de OTB em até 3 níveis), moeda, valores totais e observações. É o
documento que, aprovado, dispara o fluxo de recebimento de mercadoria, liberação de NF de entrada (`ENTLIB`) e,
posteriormente, pagamento ao fornecedor.
**Prefixo de campos:** `OC`.
**Chave de consulta / índice principal:** Ordem 1 = `OCEMP(1) + OCPED(6)`. Ordem 2 observada com
`Str(nfir,1)+DtoS(dData)` (por data). `DbSeek("1"+cPedido)` também usado com pedido isolado.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| OCEMP | NUMBER(1) | Não | Empresa | chave order 1 |
| OCPED | NUMBER(6) | Não | Número do pedido de compra | chave order 1 |
| OCFOR | CHAR (cód. fornecedor) | Não | Código do fornecedor (FK SCADGER) | `scadger->(DbSeek(jcadoc->ocfor))` |
| OCNFOR | CHAR(≈40) | Sim | Nome do fornecedor (desnormalizado de `SCADGER->RNOM_C`) | `repl ocnfor with scadger->rnom_c` |
| OCDT | DATE | Sim | Data de emissão do pedido | `jcadoc->ocdt with dDtProc` |
| OCDTLIB | DATE | Sim | Data de liberação do pedido | `jcadoc->ocdtlib with dDtProc` |
| OCDTVENC | DATE | Sim | Data de vencimento (financeiro) do pedido | uso literal |
| OCANO | NUMBER(4) | Sim | Ano de referência do pedido | `right(strzero(ocano,4),2)` |
| OCMES | NUMBER | Sim | Mês de referência do pedido | `str(ocmes,5)` |
| OCSTATUS | CHAR(1) | Sim | Status do pedido (valores observados incluem `6`,`7`,`8` como "não permite expirar/alterar": `!Str(ocstatus,1) $ "678"`) | uso literal |
| OCATEND | LOGICAL | Sim | Indicador de pedido totalmente atendido | `jcadoc->OCATEND == .f.` |
| OCAPRVOTB | CHAR/LOGICAL | Sim | Indicador de aprovação de OTB (Open To Buy) | `Select OCAPRVOTB` em `drp_agendamento.prg` |
| OCAPROV1 / OCAPROV2 / OCAPROV3 | CHAR/LOGICAL | Sim | Flags/usuários de aprovação em até 3 níveis (alçada) | uso literal |
| OCJIT | CHAR("S"/"N") | Sim | Indicador de pedido Just-In-Time | `Iif(OCJIT=="N", ...)` |
| OCLINHA | CHAR | Sim | Linha de produto do pedido | `aItens[1,COL_LINHA]` |
| OCMERC | NUMBER(15,2 não confirmada) | Sim | Valor total de mercadoria do pedido | `transform(ocmerc+ocipi, "9999.999,99")` |
| OCICM | NUMBER(15,2 não confirmada) | Sim | Valor/total de ICMS do pedido | uso literal |
| OCIPI | NUMBER(15,2 não confirmada) | Sim | Valor/total de IPI do pedido | uso literal |
| OCMOEDA | CHAR | Sim | Código da moeda do pedido (compras importadas) | uso literal [INFERÊNCIA] |
| OCPC | LOGICAL | Sim | Flag booleana (gravada com `.t./.f.`) — significado exato não confirmado | `AADD(aSql, .f.)` [INFERÊNCIA] |
| OCPED COMP (OCPEDCOMP) | NUMBER | Sim | Número de pedido complementar vinculado | uso literal |
| OCTFL | NUMBER(2) | Sim | Total de folhas do pedido (fracionamento) | `strzero(...,2)+"/"+strzero(jcadoc->octfl,2)` |
| OCTIP | CHAR | Sim | Tipo do pedido | uso literal [INFERÊNCIA] |
| OCTIPOMOV | CHAR | Sim | Tipo de movimento associado ao pedido | `aItens[1,14]` |
| OCOBS1 / OCOBS2 / OCOBS3 | CHAR | Sim | Observações do pedido (3 linhas) | uso literal |
| OCUSER | CHAR | Sim | Usuário que criou/alterou o pedido | uso literal |
| OCVPC | NUMBER(15,2 não confirmada) | Sim | Valor do pedido de compra | default `0` em insert |
| OCVPCVR | NUMBER(15,2 não confirmada) | Sim | Valor do pedido de compra (variação/reajuste) | default `0` em insert |
| OEXTREMA | CHAR("S"/"N") | Sim | Flag de situação extrema/excepcional do pedido | default `"N"` em insert |
| SR_RECNO | NUMBER | Não | Chave técnica surrogate pós-migração Oracle | uso análogo a JCOMP |

### Relacionamentos
- OCFOR → SCADGER.RCOD (cadastro geral de fornecedores/clientes)
- OCEMP + OCPED → JCOMP.PEMP + JCOMP.PPED (itens do pedido, 1:N)
- OCEMP + OCPED → JCADOCP (mesma chave — ver tabela abaixo, provável estágio "pendente" do mesmo pedido)
- Ligado indiretamente a ENTLIB.PEDIDO (liberação de NF de entrada do fornecedor referencia o pedido de compra)

### Rotinas .prg relevantes
- `gan_467.prg` — Maior concentração de lógica de cadastro/aprovação/impressão de pedidos de compra (múltiplas rotinas)
- `cor_oc.prg` — Correção de Ordem de Compra
- `edifat.prg` — Atualização de datas do pedido via faturamento EDI
- `expirar_pedidos.prg` — Expiração automática de pedidos vencidos, usa `OCDT`/`OCSTATUS`
- `drp_agendamento.prg` — Agendamento de recebimento, consulta `OCPED, OCFOR, OCSTATUS, OCAPRVOTB, OCJIT, OCATEND`
- `atual_tcf.prg` — Atualização/normalização do campo `OCNFOR` a partir do cadastro de fornecedor
- `drp_importa_pedidos_compras.prg` — Importação/criação de pedidos de compra (grava layout completo do insert)
- `cpmail_pe.prg` — Envio de e-mail com relação de pedidos pendentes (usa `OCPED, OCFOR, OCNFOR, OCMES, OCANO, OCDT, OCMERC, OCIPI`)

### Observações / Inferências assumidas
- `OCSTATUS` é numérico armazenado como caractere via `Str(ocstatus,1)`; os valores concretos do domínio (1..9) não
  foram mapeados a descrições no código grepado — recomenda-se levantamento em tabela de domínio/tela de cadastro.
- `OCPC` e `OCTIP`/`OCTIPOMOV` têm nomes ambíguos e uso limitado nos arquivos varridos; marcados como inferência.

---

## JCADOCP
**Propósito de negócio:** Mesmo layout de cabeçalho de pedido de compra que `JCADOC`, porém representando pedidos em
estágio **pendente/provisório** de aprovação (inclusive fluxo de aprovação de OTB e pedidos de e-commerce —
`e_ecommerce(jcadocp->ocped)`). Usada nos módulos de correção de pedido (`cor_oc.prg`) e de reposição/supply
(`gan_supply.prg`), e na migração Oracle é tratada como tabela irmã de `JCADOC` (`IsTableOracle("jcadocp")`).
**Prefixo de campos:** `OC` (idêntico a JCADOC, subconjunto de campos).
**Chave de consulta / índice principal:** Ordem 1 = `OCEMP(1) + OCPED(6)` — idêntica à de `JCADOC`. Também observado
`OCKEY` como campo de chave textual própria (`jcadocp->ockey`) e busca por período: `DbSeek(Str(nEmp,1)+DtoS(dData),.T.)`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| OCEMP | NUMBER(1) | Não | Empresa | chave order 1 |
| OCPED | NUMBER(6) | Não | Número do pedido | chave order 1 |
| OCKEY | CHAR | Sim | Chave alternativa/textual do pedido pendente | `"Chave: "+jcadocp->ockey` |
| OCFOR | CHAR | Não | Código do fornecedor | `scadger->(DbSetOrder(1), DbSeek(jcadocp->ocfor))` |
| OCNFOR | CHAR | Sim | Nome do fornecedor (desnormalizado) | uso literal |
| OCDT | DATE | Sim | Data de emissão | uso literal |
| OCDTLIB | DATE | Sim | Data de liberação | uso literal |
| OCANO | NUMBER(4) | Sim | Ano de referência | uso literal |
| OCMES | NUMBER | Sim | Mês de referência | uso literal |
| OCSTATUS | CHAR(1) | Sim | Status do pedido pendente | uso literal |
| OCTFL | NUMBER(2) | Sim | Folha do pedido | uso literal |
| OCLINHA | CHAR | Sim | Linha de produto | `faproveOTB(jcadocp->oclinha, ...)` |
| OCMERC | NUMBER(15,2 não confirmada) | Sim | Valor de mercadoria | uso literal |
| OCICM | NUMBER(15,2 não confirmada) | Sim | Valor de ICMS | uso literal |
| OCIPI | NUMBER(15,2 não confirmada) | Sim | Valor de IPI | uso literal |
| OCCOMP | CHAR/NUMBER | Sim | Referência de pedido complementar | uso literal [INFERÊNCIA] |
| OCAPROV1 / OCAPROV2 / OCAPROV3 | CHAR/LOGICAL | Sim | Aprovação em até 3 níveis (alçada de OTB) | `faproveOTB(...)` |
| OCUSER | CHAR | Sim | Usuário responsável | uso literal |
| SR_RECNO | NUMBER | Não | Chave técnica surrogate pós-migração Oracle | uso literal |

### Relacionamentos
- OCEMP + OCPED → JCADOC.OCEMP + JCADOC.OCPED (mesmo número de pedido, estágio diferente do fluxo)
- OCFOR → SCADGER.RCOD
- OCLINHA + campos de OTB → `faproveOTB()` (função de aprovação de Open To Buy, compara com `JCOMPP->PLOC1`, `JCADOCP->OCMERC`, `JCOMPP->PDTPREV`)
- OCPED → função `e_ecommerce(ocped)` classifica pedido como ECOMMERCE ou LOJA

### Rotinas .prg relevantes
- `gan_467.prg` — Aprovação de OTB de pedidos pendentes (função `faproveOTB`), impressão de pedido (linha "Chave: ...")
- `gan_supply.prg` — Módulo de reposição/supply chain: cria, consulta e aprova pedidos pendentes em `JCADOCP`
- `ganlib4.prg` — Rotinas auxiliares de consulta a `JCADOCP` por empresa+pedido
- `cpmail_pe.prg` — E-mail de acompanhamento de pedidos pendentes (mesmo layout de mensagem usado para JCADOC)

### Observações / Inferências assumidas
- Não há `DbCreate` para `JCADOCP` no código varrido — é tabela persistente real, migrada para Oracle sob o mesmo
  projeto RFS36907 (SP15/SP25) que tratou `JCADOC`/`JCOMP`.
- O relacionamento exato entre `JCADOC` e `JCADOCP` (se é uma tabela de staging que depois é copiada para `JCADOC`,
  ou se convivem permanentemente) não pôde ser confirmado apenas por grep; recomenda-se validação com usuário de
  negócio ou checagem de rotina de "promoção" de pedido pendente para definitivo.

---

## JNDEB
**Propósito de negócio:** Nota de Débito (ND) — documento financeiro de Contas a Pagar/Contas a Receber emitido
contra ou a favor de fornecedores/parceiros, usado para verbas de propaganda, incentivos comerciais, rebates,
sinistros de transporte e cobranças diversas. Possui fluxo de aprovação (usuário/data/hora de aprovação), vínculo
contábil (conta de débito/rebate) e vínculo com Nota Fiscal de Serviço (`JNFSERV`) quando a ND gera cobrança formal.
Rotina de baixa dedicada (`baixa_nd.prg`).
**Prefixo de campos:** `J`.
**Chave de consulta / índice principal:** Ordem padrão (1) = `JEMP(1) + JNUMERO(6)` —
`jndeb->(dbseek(str(nfir,1) + str(nnumero,6)))`. Ordem 4 também referenciada (`jndeb->(dbsetorder(4))`), critério não
totalmente identificado no trecho grepado [INFERÊNCIA: possivelmente por fornecedor ou por data].

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| JEMP | NUMBER(1) | Não | Empresa | chave order 1 |
| JNUMERO | NUMBER(6) | Não | Número da Nota de Débito | chave order 1 |
| JTIPO | CHAR(2) | Sim | Tipo da ND (valores observados: `"FI"`, `"VP"`, `"ZZ"`) | `jndeb->jtipo := "FI"` |
| JTIPOSUB | CHAR | Sim | Subtipo da ND | `cSQL += " ,jTipoSub "` |
| JFORNEC | CHAR | Sim | Código do fornecedor/patrocinador (FK SCADGER) | `jndeb->jfornec := cCodForn // codigo do patrocinador` |
| JDESCRICAO | CHAR | Sim | Descrição da ND | uso literal |
| JVALOR | NUMBER(15,2 não confirmada) | Sim | Valor da Nota de Débito | `nDesc = jndeb->jvalor*(1-(nValBaix/fnfserv->fvr))` |
| JVRBAIX | NUMBER(15,2 não confirmada) | Sim | Valor já baixado (pago/recebido) | uso literal |
| JDTCAD | DATE | Sim | Data de cadastro | uso literal |
| JDTVNCTO | DATE | Sim | Data de vencimento | uso literal |
| JDTPGTO | DATE | Sim | Data de pagamento/baixa | uso literal |
| JDTPROTOC | DATE | Sim | Data do protocolo (estorno exige protocolo) | `jndeb->JRBCONTA <> 0 .and. jndeb->JPROTOCOL` |
| JPROTOCOL | CHAR/NUMBER | Sim | Número do protocolo de estorno/baixa | uso literal |
| JPRORROG | DATE | Sim | Data de prorrogação do vencimento | `str(jnumero,6)+" "+dtoc(jdtcad)+" "+dtoc(jdtvncto)+" "+dtoc(jprorrog)` |
| JAPROVADA | LOGICAL/CHAR | Sim | Indicador de ND aprovada | uso literal |
| JDTAPROVA | DATE | Sim | Data da aprovação | uso literal |
| JHR_APROVA | CHAR (hora) | Sim | Hora da aprovação | uso literal |
| JUSRAPROVA | CHAR | Sim | Usuário que aprovou | uso literal |
| JCANCEL | LOGICAL/CHAR | Sim | Indicador de ND cancelada | uso literal |
| JDTCANC | DATE | Sim | Data do cancelamento | uso literal |
| JUSERCANC | CHAR | Sim | Usuário que cancelou | uso literal |
| JUSER | CHAR | Sim | Usuário que criou a ND | uso literal |
| JUSERBX | CHAR | Sim | Usuário que deu baixa | uso literal |
| JMANUAL | LOGICAL/CHAR | Sim | Indicador de ND lançada manualmente (x automática/integrada) | uso literal |
| JMOTIVO | CHAR(80, 2×40) | Sim | Motivo/justificativa (impresso em 2 linhas de 40) | `left(jndeb->jmotivo,40)` / `substr(jndeb->jmotivo,41,40)` |
| JOC | CHAR/NUMBER | Sim | Referência à Ordem de Compra relacionada | uso literal [INFERÊNCIA] |
| JOCORR | CHAR | Sim | Referência a ocorrência relacionada | uso literal [INFERÊNCIA] |
| JBANCO | CHAR | Sim | Código do banco para pagamento/estorno | uso literal |
| JAGENCIA | CHAR | Sim | Agência bancária | uso literal |
| JCONTA | CHAR | Sim | Conta bancária | uso literal |
| JNBCO | CHAR/NUMBER | Sim | Número identificador bancário adicional | uso literal [INFERÊNCIA] |
| JCODCONT | CHAR | Sim | Código do contato (cadastro de contato do fornecedor) | `Select ... FROM CADCLICONTACT WHERE CODCONTACT=? ... JNDEB->JCODCONT` |
| JRBCONTA | NUMBER | Sim | Conta de rebate/depósito contábil (FK RB_CONTA) | `Queryh("Select DESCCONTA from RB_CONTA WHERE CONTA_ID = "+Str(jndeb->JRBCONTA))` |
| JREBATE | NUMBER(15,2 não confirmada) | Sim | Valor de rebate associado | `jndeb->jrebate := 0 //ecrebpos->efichareb` |
| JCOD_AREA | CHAR | Sim | Código de área destino (classificação orçamentária/contábil) | `JCOD_AREA := AllTrim(hND["body"]["destinationAreaId"])` |
| JCOD_ESPE | CHAR | Sim | Código de especificação (natureza da ND) | `JCOD_ESPE := AllTrim(hND["body"]["originSpecificationId"])` |
| JCOD_FINA | CHAR | Sim | Código de finalidade | `JCOD_FINA := AllTrim(hND["body"]["finalityId"])` |
| JCOD_ORIG | CHAR | Sim | Código de origem da ND | `cOrigem := jndeb->JCOD_ORIG` |
| JCOMPETE | CHAR(6, AAAAMM) | Sim | Mês de competência contábil | `SUBSTR(JCOMPETE,1,2)+SUBSTR(JCOMPETE,4,4)` |
| JFLAGCTB | LOGICAL/CHAR | Sim | Flag de já contabilizado | uso literal [INFERÊNCIA] |
| JLIN | CHAR | Sim | Linha de produto/negócio associada | `"Linha: "+jndeb->jlin+" "+elinha->nlinha` (FK ELINHA) |
| JNFSERV | CHAR/NUMBER | Sim | Referência à Nota Fiscal de Serviço gerada a partir da ND | `nNfServ = cria_nfsrv(jndeb->jnumero)` (FK FNFSERV) |
| JSUBCOD | CHAR | Sim | Subcódigo de classificação | uso literal [INFERÊNCIA] |
| JIMPR | LOGICAL/CHAR | Sim | Flag de já impressa | uso literal [INFERÊNCIA] |
| JCPG | CHAR | Sim | Condição de pagamento associada | uso literal [INFERÊNCIA] |
| JOBS / JOBSREC / JOBSREC1..4 | CHAR | Sim | Observações da ND (livre e por recebimento) | uso literal |
| GDESCR / CDESCR1..5 | CHAR | Sim | Campos de descrição auxiliares (provável junção com tabela de tipos `JNDEBTP`) | uso literal [INFERÊNCIA] |
| SR_RECNO | NUMBER | Não | Chave técnica surrogate pós-migração Oracle | `Str(If(lJndebOracle,sr_recno,recno()),8)` |

### Relacionamentos
- JFORNEC → SCADGER.RCOD (fornecedor/patrocinador)
- JTIPO → JNDEBTP.JTIPO (tabela de tipos de ND, com `JDESCRICAO`) — `seek jndeb->jtipo` em `jndebtp`
- JRBCONTA → RB_CONTA.CONTA_ID (plano de contas de rebate)
- JCODCONT → CADCLICONTACT.CODCONTACT (contato do fornecedor)
- JNFSERV → FNFSERV (Nota Fiscal de Serviço gerada para cobrança da ND)
- JNUMERO (mãe) referenciado por outras NDs "filhas" no mesmo processo de consolidação (`NOTA_MAE`/`NOTA_FILHA` em `gan_467.prg`) — sugere estrutura de ND "mãe/filha" para split de pagamento
- Complementada por tabela `JNDEBCP` (não documentada aqui — fora do escopo solicitado, mas referenciada nas mesmas rotinas como possível tabela de itens/complemento da ND)
- Relacionada a `EPEND`/ocorrências de sinistro de transporte via `consultasinistros.prg`

### Rotinas .prg relevantes
- `baixa_nd.prg` — Baixa (liquidação) de Nota de Débito, calcula desconto sobre `JVALOR`
- `fincentivo.prg` — Geração de ND de incentivo/verba de propaganda para patrocinador (`JTIPO := "FI"`)
- `consultasinistros.prg` — Consulta e geração de ND relacionada a sinistros de transporte/seguro
- `api-invoice_nd.prg` — API de integração (fila ESB) com parceiro SoftExpert para criação/atualização de ND (PPM387 — Automação de Verbas)
- `gan_467.prg` — Maior concentração de telas de cadastro, aprovação, estorno e impressão de ND
- `gan_23f.prg` — Geração de Nota Fiscal de Serviço a partir da ND (`cria_nfsrv`)

### Observações / Inferências assumidas
- `JTIPO` é um código curto (2 caracteres) com pelo menos os valores `FI`, `VP`, `ZZ` observados no código; o
  dicionário completo de tipos está na tabela de lookup `JNDEBTP` (fora do escopo solicitado).
- Existe uma tabela `JNDEBCP` (complemento) tratada em paralelo a `JNDEB` em várias rotinas (mesmo padrão
  `IsTableOracle`), mas como não está na lista de tabelas solicitadas, não foi detalhada — apenas citada como
  relacionamento.
- Estrutura "ND mãe/filha" (split de uma ND em várias, ou consolidação de várias em uma) inferida pelo padrão de
  variáveis `NOTA_MAE`/`NOTA_FILHA` — merece confirmação com usuário de negócio.

---

## RETBOLBRAD
**Propósito de negócio:** Controle de retorno/registro de **boletos bancários** (Bradesco/Santander) emitidos para
cobrança de pedidos (inclusive pedidos de e-commerce/VTEX e marketplace/Terra). Guarda status do boleto, valor pago,
vínculo com a Nota Fiscal de saída gerada após o pagamento confirmado, e dados de conciliação bancária. É a única
tabela deste domínio que trata de boletos bancários "de verdade" (emissão/baixa/registro).
**Prefixo de campos:** nenhum prefixo fixo (nomes de campo descritivos, sem convenção Clipper de 1 letra).
**Chave de consulta / índice principal:** Ordem 1 (padrão) = `EMPRESA(1) + FILIAL + PEDIDO(7) + TABELA` —
`dbSeek("1"+lcFilial+Str(lnPedido,7)+lcTabela)`. Ordem 3 também observada com a mesma composição
(`DbSetOrder(3), DbSeek(str(semp,1)+sfil+str(sped,7)+stab)`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | NUMBER(1) | Não | Empresa | chave order 1/3 |
| FILIAL | CHAR | Não | Filial | chave order 1/3 |
| PEDIDO | NUMBER(7) | Não | Número do pedido de venda | chave order 1/3; `retbolbrad->PEDIDO := lnPedidoNovo` |
| TABELA | CHAR | Não | Código da tabela de preço/canal de venda do pedido | chave order 1/3 |
| CODIGO | CHAR/NUMBER | Sim | Código de identificação do registro/linha de retorno | uso literal [INFERÊNCIA] |
| STATUS | CHAR(1) | Sim | Status do boleto (`"P"` = pendente/processando; `"*"` observado como outro estado, possivelmente "processado/erro") | `retbolbrad->STATUS := "P"`; `if retbolbrad->status == "*"` |
| DATA | DATE | Sim | Data de referência/emissão | `DToC(retbolbrad->DATA)` |
| DTENTREGA | DATE | Sim | Data de entrega (usado em conjunto com `TIPOENTREGA`) | uso literal |
| PERIODO | CHAR/DATE | Sim | Período de referência do processamento | uso literal [INFERÊNCIA] |
| ULTIMOPROC | DATE/DATETIME | Sim | Data/hora do último processamento do registro | uso literal [INFERÊNCIA] |
| VALORPAGO | NUMBER(15,2 não confirmada) | Sim | Valor efetivamente pago no boleto | `Transform(retbolbrad->VALORPAGO, "@E 999,999,999.99")` |
| TITULO | CHAR | Sim | Número/identificador do título bancário | `cTitAux := retbolbrad->titulo` |
| SANTANDER | LOGICAL | Sim | Flag indicando boleto emitido/processado via banco Santander | `If retbolbrad->santander` |
| EMPRESABCO | CHAR | Sim | Código do "cedente"/empresa junto ao banco (usado para checar convênio, ex. `"1061550"`) | `right(retbolbrad->empresabco,7) = "1061550"` |
| SERVNF_BO | LOGICAL/CHAR | Sim | Flag indicando se o boleto refere-se a serviço faturado em NF (Nota Fiscal de Serviço) | `!retbolbrad->SERVNF_BO` |
| NF | NUMBER(6 não confirmada) | Sim | Número da Nota Fiscal de saída vinculada ao pedido pago | `RetBolBrad->nf := frSaid->snumdoc` |
| FILNF | CHAR | Sim | Filial de emissão da NF vinculada | `RetBolBrad->filnf := frSaid->sfil` |
| SERIE | CHAR | Sim | Série da NF vinculada | `RetBolBrad->serie := frSaid->sserie` |
| CODTRANSP | CHAR/NUMBER | Sim | Código da transportadora (entrega) | uso literal [INFERÊNCIA] |
| TIPOENTREGA | CHAR | Sim | Tipo de entrega associado ao pedido | uso literal [INFERÊNCIA] |
| PEDTERRA | CHAR/NUMBER | Sim | Identificador do pedido no marketplace Terra (`pedsite`) | `EMultiTefSite(retbolbrad->pedterra,...)`; `WHERE pedsite = ?" ; AAdd(aSQL, RetBolBrad->pedterra)` |
| PEDVTEX | CHAR/NUMBER | Sim | Identificador do pedido na plataforma VTEX (e-commerce) | uso literal, correlato a `Left(arquivo,5)=="vtex_"` |
| ARQUIVO | CHAR | Sim | Nome do arquivo de origem do registro de retorno (ex. prefixo `"vtex_"`) | `Left(retbolbrad->arquivo,5) == "vtex_"` |
| OBS | CHAR | Sim | Observações (ex. referência de NF gravada após emissão) | `retbolbrad->obs := " NF:"+...` |

### Relacionamentos
- EMPRESA + FILIAL + PEDIDO + TABELA → FRSAID (pedido/romaneio de saída) — mesma chave usada em `frsaid->semp/sfil/sped/stab`
- EMPRESA + FILIAL + PEDIDO + TABELA → FCARPED (carga do pedido) — `fcarped->(DbSetOrder(1), DbSeek(...))`
- NF + FILNF + SERIE → FRSAID.SNUMDOC/SFIL/SSERIE (Nota Fiscal de saída gerada pós-pagamento)
- PEDTERRA → TEFSITE (registro de transação eletrônica de pagamento do pedido de site/marketplace)
- Relaciona-se com FRSERV_TMP (conferência de valor de serviço vs. valor pago do boleto)

### Rotinas .prg relevantes
- `ganlib2.prg` (`procRetBoleto`, por volta da linha 48799) — Rotina central de processamento do retorno de boletos Bradesco/Santander
- `bolbrad_pedido.prg` — Consulta/impressão de boleto por pedido, valida se pedido já foi pago via VTEX
- `caixa_lib.prg` — Integração do boleto com o fechamento de caixa/PDV (grava NF vinculada após emissão)
- `cor_retbolbrad.prg` — Correção manual de registros de retorno de boleto
- `cor_arr_wcs.prg` / `cor_dne_wcs.prg` — Correção de arrecadação/desconto associado ao boleto (integração WCS)
- `ediimp.prg` — Importação de dados de boleto via EDI

### Observações / Inferências assumidas
- Não foi possível confirmar exaustivamente o tamanho de `PEDIDO` (7) em todos os pontos; alguns trechos usam
  `Str(pedido,7)` como padrão dominante, adotado aqui.
- `CODIGO`, `PERIODO`, `ULTIMOPROC`, `CODTRANSP`, `TIPOENTREGA` aparecem no levantamento de campos únicos mas com
  baixa frequência de uso nos arquivos grepados — marcados como inferência de tipo.

---

## BLBOLETIM
**Propósito de negócio:** ⚠️ **Não é boleto bancário.** É o **Boletim de Avaliação de Desempenho** de vendedores/
colaboradores — registro detalhado, por indicador (`CODINDIC`/`CODSUBIND`), da nota mensal obtida por cada
funcionário (`CODFC` = código da ficha cadastral do colaborador) em determinado boletim/tipo de boletim
(`CODBOL`/`TIPOBOL`). Alimenta cálculo de metas, comissionamento e remuneração variável.
**Prefixo de campos:** nenhum (nomes descritivos).
**Chave de consulta / índice principal:** Ordem 1 = `TIPOBOL + CODBOL + ANO(4) + MES(2) + CODFC + CODINDIC +
[CODSUBIND]` — `DbSeek(cTipoBol+cBoletim+Str(nAno,4)+Str(nMes,2)+cVendedor+cIndi+cSubIndi)`. Ordem 2 =
`TIPOBOL + CODFC + ANO(4) + MES(2) [+ CODINDIC]`. Ordem 7 = `TIPOBOL + ANO(4) + MES(2)`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TIPOBOL | CHAR | Não | Tipo de boletim (FK BLTIPBOL) | chave order 1/2/7 |
| CODBOL | CHAR | Não | Código do boletim | chave order 1 |
| ANO | NUMBER(4) | Não | Ano de referência | chave order 1/2/7 |
| MES | NUMBER(2) | Não | Mês de referência | chave order 1/2/7 |
| CODFC | CHAR | Não | Código do colaborador/vendedor (ficha cadastral) | chave order 1/2 |
| CODINDIC | CHAR | Sim | Código do indicador avaliado | `DbSetOrder(3), DbSeek(cIndicador)` |
| CODSUBIND | CHAR | Sim | Código do subindicador (quando o indicador se desdobra) | `Iif(cSubIndi==NIL,"",cSubIndi)` |
| TABELA | CHAR | Sim | Tabela/canal associado ao cálculo | uso literal |
| ATIVO | CHAR("S"/"N") | Sim | Indicador de registro ativo | uso literal |
| DIA_CALC | DATE/NUMBER | Sim | Dia em que o cálculo foi realizado | uso literal [INFERÊNCIA] |
| DIAS_TRAB | NUMBER | Sim | Dias trabalhados no período (usado como filtro `> 0`) | `b.dias_trab > 0` |
| META | NUMBER(15,2 não confirmada) | Sim | Meta do período para o indicador | `blboletim->meta := nMetaVend` |
| METAMIN | NUMBER(15,2 não confirmada) | Sim | Meta mínima aceitável | uso literal |
| REALIZADO | NUMBER(15,2 não confirmada) | Sim | Valor/quantidade realizada no período | uso literal |
| PESO | NUMBER(5,2 não confirmada) | Sim | Peso do indicador na nota final | `blboletim->PESO := nPeso` |
| PESOSUB | NUMBER(5,2 não confirmada) | Sim | Peso do subindicador | uso literal |
| NOTA | NUMBER(5,2 não confirmada) | Sim | Nota obtida no indicador | uso literal |
| NOTAS | NUMBER | Sim | Quantidade/contagem de notas (agregação) | uso literal [INFERÊNCIA] |
| NOTACHAM | NUMBER(5,2 não confirmada) | Sim | Nota relativa a "chamados" (atendimento) | uso literal |
| NOTAOCOR | NUMBER(5,2 não confirmada) | Sim | Nota relativa a "ocorrências" | uso literal |
| NOTAMAX | NUMBER(5,2 não confirmada) | Sim | Nota máxima possível | uso literal |
| NOTAQUALI | NUMBER(5,2 não confirmada) | Sim | Nota de qualidade | uso literal [INFERÊNCIA] |
| NOTAQUANT | NUMBER(5,2 não confirmada) | Sim | Nota de quantidade | uso literal [INFERÊNCIA] |
| QTDCHAM | NUMBER | Sim | Quantidade de chamados no período | `blboletim->qtdcham := nChamados` |
| QTDOCOR | NUMBER | Sim | Quantidade de ocorrências no período | `blboletim->qtdocor := nOcorrencias` |
| MEDIACHAM | NUMBER(5,2 não confirmada) | Sim | Média de chamados | uso literal |
| MEDIAOCOR | NUMBER(5,2 não confirmada) | Sim | Média de ocorrências | uso literal |
| TIPBOL | CHAR | — | **Não é campo real** — ocorre apenas em comentário de código (`// ** blboletim->tipbol+codbol+ano`); o campo verdadeiro é `TIPOBOL` | comentário em `ganlib3.prg:4758` |
| SR_RECNO | NUMBER | Não | Chave técnica surrogate | uso literal |

### Relacionamentos
- TIPOBOL → BLTIPBOL.TIPOBOL (cadastro de tipos de boletim, com `MESFECH`/`ANOFECH` = fechamento)
- TIPOBOL + ANO + MES + CODINDIC + CODSUBIND + TABELA → BLNOTARAJ (notas de reajuste/correção do boletim)
- TIPOBOL + CODBOL + ANO + MES + CODFC + TABELA → BLBOLETIMS (versão sintética/consolidada, ver abaixo)
- CODFC → cadastro de colaborador/vendedor (ficha cadastral — tabela de RH/vendedores, não identificada explicitamente no grep)
- Referenciado por FP_OCORR indiretamente via `QTDOCOR` (quantidade de ocorrências do colaborador no período)

### Rotinas .prg relevantes
- `bl_rotinas.prg` — Rotina principal de cálculo, consulta e manutenção dos boletins de avaliação (função central do módulo)
- `gan_abce.prg` — Tela/consulta de boletim por vendedor (ABC de vendas/avaliação)
- `ganlib3.prg` — Rotinas auxiliares de consulta e listagem de boletins

### Observações / Inferências assumidas
- `TIPBOL` foi identificado como falso positivo de campo (apenas comentário); documentado aqui para que outra IA
  não tente recriar um campo inexistente.
- Diversos campos de nota/peso/meta não têm precisão numérica confirmada por ausência de DDL — todos marcados como
  "não confirmada".

---

## BLBOLETIMS
**Propósito de negócio:** ⚠️ Também **não é boleto bancário** — é a versão **sintética/consolidada** do boletim de
avaliação por vendedor (agregando os indicadores detalhados de `BLBOLETIM` em uma nota final por colaborador/mês),
conforme comentário no próprio código-fonte: *"Sintetico, por vendedor dos indicadores acima."* (`bl_rotinas.prg`).
**Prefixo de campos:** nenhum (nomes descritivos, mesmo padrão de BLBOLETIM).
**Chave de consulta / índice principal:** Ordem 1 = `TABELA + TIPOBOL + CODBOL + ANO(4) + MES(2) + CODFC`. Ordem 2 =
`TIPOBOL + ANO(4) + MES(2)`. Ordem 5 = `TIPOBOL + CODFC + ANO(4) + MES(2)`. Ordem 6 = `TIPOBOL + ANO(4) + MES(2)`
(variação observada em rotina de processamento em lote).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TABELA | CHAR | Não | Tabela/canal de referência | chave order 1 |
| TIPOBOL | CHAR | Não | Tipo de boletim (FK BLTIPBOL) | chave order 1/2/5/6 |
| CODBOL | CHAR | Não | Código do boletim | chave order 1 |
| ANO | NUMBER(4) | Não | Ano de referência | chave order 1/2/5/6 |
| MES | NUMBER(2) | Não | Mês de referência | chave order 1/2/5/6 |
| CODFC | CHAR | Não | Código do colaborador/vendedor | chave order 1/5; `blboletims->codfc` |
| GRUPOLIN | CHAR | Sim | Grupo de linha de produto associado (FK BLGRUPLINI) | `cGrupoLin := blgruplini->grupolin` |
| ATIVO | CHAR("S"/"N") | Sim | Indicador de registro ativo | uso literal |
| META | NUMBER(15,2 não confirmada) | Sim | Meta consolidada do período | uso literal |
| NOTA | NUMBER(5,2 não confirmada) | Sim | Nota final consolidada | uso literal |
| SR_RECNO | NUMBER | Não | Chave técnica surrogate | uso literal |

### Relacionamentos
- TIPOBOL + CODBOL + ANO + MES + CODFC + TABELA → BLBOLETIM (detalhe por indicador, N:1 consolidação)
- TIPOBOL → BLTIPBOL.TIPOBOL
- GRUPOLIN → BLGRUPLINI.GRUPOLIN (cadastro de grupos de linha, que por sua vez relaciona `CODSUBLIN`)
- TIPOBOL + CODBOL → BLBOLCAD (cadastro geral do boletim: `CODIGO, DESCRICAO, GRUPOLIN, TIPOBOL`)

### Rotinas .prg relevantes
- `bl_rotinas.prg` — Cálculo/consolidação do boletim sintético (`bl_calc_boletim`), processamento em lote por período
- `gan_abce.prg` — Consulta de boletim sintético por vendedor
- `ganlib3.prg` — Listagem/relatório de boletins sintéticos

### Observações / Inferências assumidas
- Layout de campos muito mais enxuto que `BLBOLETIM` (tabela "resumo"); é plausível que existam campos adicionais
  de nota por subindicador não capturados nos arquivos varridos.

---

## FLIBCRED
**Propósito de negócio:** Registro de **liberação de crédito** para retirada de mercadoria comprada a prazo/crediário
no caixa/PDV — controla quem (usuário) liberou, quando (data/hora) e o valor do título de contas a receber (`TCREC`)
que autorizou a liberação da entrega/retirada do produto. Nome provável: "Fatura/Fluxo LIBerado por CREDito".
**Prefixo de campos:** nenhum fixo (nomes descritivos curtos).
**Chave de consulta / índice principal:** Ordem 1 = `REMP(1) + RFIL + RDOCNUM(6) + RSERIE` (mesma composição de
chave do título de contas a receber `TCREC`) — `DbSetOrder(1), DbSeek(Str(REMP,1)+RFIL+Str(RDOCNUM,6)+RSERIE)`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMP | NUMBER(1) | Não | Empresa (nome de campo real inferido pelo padrão REMP do título de origem) | chave order 1 [INFERÊNCIA de nome — grep literal encontrou apenas `flibcred->emp`] |
| FILIAL | CHAR | Não | Filial | chave order 1 |
| DOCNUM | NUMBER(6) | Não | Número do documento (título/nota) — copiado de `TCREC->RDOCNUM` | `FLIBCRED->DOCNUM := TCREC->RDOCNUM` |
| SERIE | CHAR | Não | Série do documento — copiada de `TCREC->RSERIE` | chave order 1 |
| DOCTIP | CHAR | Sim | Tipo do documento liberado | uso literal [INFERÊNCIA] |
| CODCLI | CHAR/NUMBER | Sim | Código do cliente titular do crédito liberado | uso literal [INFERÊNCIA] |
| VALOR | NUMBER(15,2 não confirmada) | Sim | Valor liberado — copiado de `ABS(TCREC->RVAL)` | `FLIBCRED->VALOR := ABS(TCREC->RVAL)` |
| DTLIB | DATE | Sim | Data da liberação (`Date()` no momento da liberação) | `FLIBCRED->DTLIB := Date()` |
| HRLIB | CHAR (hora "HH:MM:SS") | Sim | Hora da liberação (`Time()`) | `FLIBCRED->HRLIB := Time()` |
| USRLIB | CHAR | Sim | Usuário que liberou o crédito | uso literal |
| USRLINUX | CHAR | Sim | Login/usuário de sistema operacional (auditoria) do terminal que liberou | uso literal [INFERÊNCIA] |
| FILLIB | CHAR | Sim | Filial em que ocorreu a liberação (pode divergir da filial do documento, ex. liberação centralizada) | `FLIBCRED->FILLIB + " " + SPARAMTO->(...)` |
| TABELA | CHAR | Sim | Tabela de referência (metadado técnico, comum às tabelas do sistema) | uso literal [INFERÊNCIA] |

### Relacionamentos
- EMP + FILIAL + DOCNUM + SERIE → TCREC (título de Contas a Receber que originou a necessidade de liberação de crédito)
- FILLIB → SPARAMTO.PDOCRS (parametrização de documentos por filial)

### Rotinas .prg relevantes
- `caixa_lib.prg` — Grava liberação de crédito no momento da confirmação de pagamento/retirada no PDV (múltiplos pontos: linhas ~16141, ~16298, ~16740)
- `ganlib3.prg` — Consulta de liberações de crédito por título, monta vetor de auditoria (`aVetAux`)

### Observações / Inferências assumidas
- O grep literal de campos retornou `flibcred->emp` (não `remp`), mas o padrão de chave usado nas buscas
  (`Str(REMP,1)+RFIL+Str(RDOCNUM,6)+RSERIE`) é construído a partir da fonte `TCREC`, não necessariamente o nome do
  campo em `FLIBCRED`; mantido `EMP/FILIAL/DOCNUM/SERIE` como nomes de campo (confirmados pelo grep direto), mas a
  correspondência à chave de `TCREC` está documentada para deixar claro o relacionamento.
- `DOCTIP`, `CODCLI` e `TABELA` não tiveram uso direto (`flibcred->doctip`, `flibcred->codcli`, `flibcred->tabela`)
  localizado com contexto suficiente para descrição segura — mantidos como inferência de baixa confiança.

---

## FP_OCORR
**Propósito de negócio:** Registro de **ocorrências vinculadas a um Pedido de Cobrança** (`FCPED_CP`) — histórico de
contatos, reclamações e tratativas (inclusive jurídicas — `PAJUD1`/`PAJUD2`) relacionados a um pedido em processo de
cancelamento/devolução ou de cobrança de serviço. Consultado tanto na rotina de atendimento (`gan_1.prg`,
`gan_23f.prg`, `gan_89.prg`) quanto na de cancelamento de devolução (`canc_dev.prg`).
**Prefixo de campos:** `P`.
**Chave de consulta / índice principal:** Ordem 1 = `PEMP(1) + PFIL + PPED(7) + PTAB + PFGQ` —
`fp_ocorr->(DbSetOrder(1), DbSeek(Str(demp,1)+dfil+Str(dped,7)+dtab+dfilgq))`, onde os valores de origem vêm do
pedido de cobrança `FCPED_CP` (campos `DEMP/DFIL/DPED/DTAB/DFILGQ`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PEMP | NUMBER(1) | Não | Empresa | chave order 1 |
| PFIL | CHAR | Não | Filial | chave order 1 |
| PPED | NUMBER(7) | Não | Número do pedido de cobrança (FK FCPED_CP.DPED) | chave order 1 |
| PTAB | CHAR | Não | Tabela/canal do pedido | chave order 1 |
| PFGQ | CHAR | Não | Filial GQ (garantia/qualidade) ou filial de origem do pedido (copiado de `FCPED_CP->DFILGQ`) | `repl ... pfgq with fcped_cp->dfilgq` |
| PCOD | CHAR/NUMBER | Sim | Código da ocorrência (valor observado: `"99"` gravado em cancelamento de devolução) | `repl pcod with "99"` |
| PCODPRO | CHAR | Sim | Código do produto relacionado à ocorrência | uso literal |
| PSEQ | NUMBER | Sim | Sequência da ocorrência dentro do pedido | uso literal |
| PSTATUS | CHAR(1) | Sim | Status da ocorrência (aberta/tratada) | uso literal |
| PDTSOL | DATE | Sim | Data de solicitação da ocorrência (usado com `IS NOT NULL`/`IS NULL` para filtrar pendentes) | `where pdtocor between ? and ? and pdtsol is not null` |
| PDTOCOR | DATE | Sim | Data em que a ocorrência foi registrada/tratada | `copy to &arq1 while fp_ocorr->pdtocor<=dt2` |
| PHRENT | CHAR (hora) | Sim | Hora de entrada/registro da ocorrência | uso literal |
| PHRLIG | CHAR (hora) | Sim | Hora da ligação (atendimento telefônico) | uso literal |
| PDET / PDET1..4 | CHAR | Sim | Detalhamento textual da ocorrência (múltiplas linhas) | `select ... PDET1,PDET2,PDET3,PDET4 ... from fp_ocorr` |
| PAJUD1 / PAJUD2 | CHAR/LOGICAL | Sim | Indicadores/observações de encaminhamento jurídico (ajuizamento) | uso literal [INFERÊNCIA] |
| PCHAVESERV | CHAR | Sim | Chave de referência a um serviço/ordem de serviço vinculado | `cSql += "pchaveserv=? AND "` |
| PUSER | CHAR | Sim | Usuário responsável pelo registro | `if(sopc="S", myat(alltrim(fp_ocorr->puser), ...))` |

### Relacionamentos
- PEMP + PFIL + PPED + PTAB + PFGQ → FCPED_CP (Pedido de Cobrança) — origem direta dos valores de chave
- PCOD → FC_OCORR.CDESC (tabela de descrição de código de ocorrência — `fc_ocorr->cdesc`)
- Utilizado em conjunto com `FC_OCORR` na mesma rotina de listagem (`av3[yx] = ... + padr(subs(fc_ocorr->cdesc,24),24) + ...`)

### Rotinas .prg relevantes
- `canc_dev.prg` — Cancelamento de devolução: grava ocorrência com `PCOD = "99"` ao processar cancelamento
- `gan_23f.prg` — Grande bloco de rotinas fiscais/atendimento que consulta/gera ocorrências (`fp_ocorr`) vinculadas a `octmp->pfgq`
- `ganlib1.prg` — Rotinas de consulta de ocorrências por chave de pedido (`fp_ocorr->(dbseek(cChavePedido))`)
- `ganlib2.prg` — Integração via `TCREC`/`hRegtp` para localizar ocorrências relacionadas a título
- `gan_89.prg` — Migração de acesso Oracle (`IsTableOracle("fp_ocorr")`) em rotinas de atendimento
- `bl_rotinas.prg` — Uso de `QTDOCOR`/contagem de ocorrências por colaborador no cálculo do boletim de avaliação (`BLBOLETIM`)

### Observações / Inferências assumidas
- `PAJUD1`/`PAJUD2` foram localizados apenas na lista de campos únicos (baixa frequência de uso com contexto
  textual nos arquivos grepados); nome sugere "ajuizamento" mas não há confirmação direta de negócio.
- O `DbSeek` mais completo encontrado em `ganlib2.prg:79679` inclui segmentos adicionais
  (`+hRegtp:cgrup+hRegtp:ccota+hRegtp1:dcod`) além da chave de 5 campos confirmada em `gan_23f.prg`/`canc_dev.prg`;
  não foi possível confirmar se esses segmentos extras correspondem a uma ordem alternativa de `FP_OCORR` ou a uma
  tabela distinta com o mesmo alias reaproveitado — marcado como [INFERÊNCIA] e recomendação de validação.

---

## ENTLIB
**Propósito de negócio:** **Entrada Liberada** — controle de liberação de Notas Fiscais de Entrada de fornecedor
para conferência/pagamento. Registra a NF do fornecedor (CNPJ, número, série, data de emissão), o pedido de compra
de origem, dados de frete/CFOP, e quem/quando liberou o processo (usuário e data de liberação), incluindo
tratamento de cross-docking. É o "portão" entre o recebimento físico da mercadoria e a liberação da NF para o fluxo
financeiro de contas a pagar.
**Prefixo de campos:** nenhum fixo (nomes descritivos).
**Chave de consulta / índice principal:** Ordem 1 = `CNPJ + NF` (ou `CNPJ + NF + DTOS(DTEMISSAO) + STR(SEQNF,2)` em
buscas mais específicas) — `entlib->(DbSetOrder(1), DbSeek(cnpj+nota))`. Ordem 2 = `StrZero(doc_externo,9) + FILIAL`
— `entlib->(DbSetOrder(2), DbSeek(StrZero(tdocext,9)+tfil))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CNPJ | CHAR(14) | Não | CNPJ do fornecedor emissor da NF | chave order 1 |
| NF | CHAR(9 não confirmada, armazenado como texto) | Não | Número da Nota Fiscal do fornecedor | chave order 1; `Val(ENTLIB->nf)` confirma armazenamento textual |
| SERIE | CHAR | Sim | Série da NF | `EhCrossDocking(nfir, ..., ENTLIB->serie)` |
| SEQNF | NUMBER(2) | Sim | Sequência da NF (quando há múltiplas parcelas/remessas da mesma NF) | `str(entlib->seqnf,2)` |
| DTEMISSAO | DATE | Sim | Data de emissão da NF do fornecedor | chave composta e comparações |
| FILIAL | CHAR | Sim | Filial que recebeu a mercadoria | `entlib->filial==ffir` |
| CODFOR | CHAR | Sim | Código do fornecedor (FK SCADGER) | `erent->(dbseek(...+entlib->codfor))` |
| PEDIDO | CHAR/NUMBER | Sim | Número do pedido de compra de origem | uso literal |
| PED_ORIGEM | CHAR/NUMBER | Sim | Pedido de origem (quando difere do pedido de recebimento, ex. cross-docking) | uso literal [INFERÊNCIA] |
| DATAENTRAD | DATE | Sim | Data de entrada física da mercadoria | uso literal |
| DTVENCTO | DATE | Sim | Data de vencimento financeiro da NF | uso literal |
| DTLIB | DATE | Sim | Data de liberação da NF para pagamento | uso literal |
| USRLIB | CHAR | Sim | Usuário que liberou a NF | uso literal |
| DTAPREV | DATE | Sim | Data prevista (genérica) | uso literal [INFERÊNCIA] |
| DTPREVISAO | DATE | Sim | Data de previsão (possível redundância/duplicidade com DTAPREV) | uso literal [INFERÊNCIA] |
| DTDESPACHO | DATE | Sim | Data de despacho da mercadoria pelo fornecedor | uso literal [INFERÊNCIA] |
| USRPREV | CHAR | Sim | Usuário que definiu a previsão | uso literal [INFERÊNCIA] |
| AGENDADO | LOGICAL/CHAR | Sim | Indicador de recebimento agendado | uso literal [INFERÊNCIA] |
| CFOP | CHAR(4) | Sim | Código Fiscal de Operação da NF | uso literal |
| FRETE | NUMBER(15,2 não confirmada) | Sim | Valor de frete da NF | uso literal |
| TIPODOC | CHAR | Sim | Tipo de documento (NF normal, complementar, devolução etc.) | uso literal [INFERÊNCIA] |
| CHAVEENTRA | CHAR(44, chave de acesso NF-e) | Sim | Chave de acesso da NF-e de entrada | uso literal [INFERÊNCIA] |
| CONFNSERIE | LOGICAL | Sim | Indicador de conferência de número de série (produtos serializados) — calculado via `MyAt(FRSAID->STIPDOC, Regua("_LIBERATIPOCARGA"))>0` | `ENTLIB->CONFNSERIE := ...` |
| SUMARIZADO | LOGICAL/CHAR | Sim | Indicador de registro sumarizado/consolidado | uso literal [INFERÊNCIA] |
| ARQ | CHAR | Sim | Nome/identificador de arquivo de origem (integração) | uso literal [INFERÊNCIA] |
| DATA_REF | DATE | Sim | Data de referência do processamento | uso literal [INFERÊNCIA] |
| HORA_REF | CHAR (hora) | Sim | Hora de referência do processamento | uso literal [INFERÊNCIA] |

### Relacionamentos
- CODFOR → SCADGER.RCOD (fornecedor)
- PEDIDO / PED_ORIGEM → JCADOC.OCPED (pedido de compra de origem)
- CNPJ + NF + DTEMISSAO + SEQNF → DETENTLIB (tabela de itens/detalhe da NF de entrada liberada — não documentada aqui, fora do escopo solicitado, mas fortemente acoplada: `DETENTLIB->(dbSeek(entlib->cnpj+entlib->nf+dtos(entlib->dtemissao)+str(entlib->seqnf,2)))`)
- StrZero(doc_externo,9) + FILIAL → ERENT (documento externo relacionado, usado em cancelamento de devolução)
- FILIAL + NF + SERIE → CARGAENTCP (carga de entrada em conferência de pátio)

### Rotinas .prg relevantes
- `gan_1.prg` — Módulo de recepção/conferência de mercadoria; grava `ENTLIB->CONFNSERIE`, trata cross-docking (`EhCrossDocking`)
- `canc_dev.prg` — Cancelamento de devolução: localiza `ENTLIB` por documento externo/filial e consulta `DETENTLIB`
- `acertaqr.prg` — Acerto de QR/código de recebimento vinculado à NF liberada
- `cad_mastersaf.prg` — Interface com MasterSAF (fiscal) usando dados de `ENTLIB`
- `edinfimp.prg` — Importação EDI de informações de NF de entrada
- `expirar_pedidos.prg` — Consulta `DETENTLIB` (detalhe) para expiração de itens vinculados a NF liberada

### Observações / Inferências assumidas
- Vários campos de data (`DTAPREV`, `DTPREVISAO`, `DTDESPACHO`) têm nomes muito semelhantes e podem representar o
  mesmo conceito em estágios diferentes do fluxo de recebimento — não foi possível diferenciá-los com certeza pelo
  grep disponível.
- `DETENTLIB` é tratada como tabela irmã obrigatória de `ENTLIB` (relação cabeçalho/detalhe) em praticamente todas
  as rotinas que usam `ENTLIB`, mas não constava na lista de tabelas solicitadas — documentada apenas como
  relacionamento.

---

## EPEND
**Propósito de negócio:** **Entrega/Expedição Pendente** — fila de Notas Fiscais de venda (saída) com mercadoria
ainda não retirada/entregue ao cliente (produtos de grande porte, retirada em loja ou entrega agendada). Controla
localização física no depósito (`PRUA`, `PBOX`), quantidade e volumes pendentes, datas de coleta/entrega e valor da
NF. É consultada no fechamento de caixa (PDV) e nas rotinas de expedição/logística.
**Prefixo de campos:** `P`.
**Chave de consulta / índice principal:** Ordem 1 = `PEMP(1) + PFIL + PNF(6) [+ PSERIE]` (comentário no código:
`//STR(PEMP,1)+PFIL+STR(PNF,6)+PCOD`, embora o uso predominante nos `DbSeek` reais empregue `PSERIE` em vez de
`PCOD` como quarto segmento da chave) — `EPEND->(DbSetOrder(1), DbSeek(Str(NFIR,1)+FFIR+Str(nNF,6)))`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PEMP | NUMBER(1) | Não | Empresa | chave order 1 |
| PFIL | CHAR | Não | Filial | chave order 1 |
| PNF | NUMBER(6) | Não | Número da Nota Fiscal de saída pendente de entrega | chave order 1 |
| PSERIE | CHAR | Sim | Série da NF (usado em chave estendida, ex. `str(nfir,1)+ffir+str(pnf,6)+pserie`) | `cChave:= str(nfir,1)+ffir+str(epend->pnf,6)+epend->pserie` |
| PCOD | CHAR | Sim | Código do produto (mencionado em comentário de chave alternativa) | comentário `atualiza_qtdetg.prg` |
| PTIPDOC | CHAR | Sim | Tipo de documento pendente | uso literal [INFERÊNCIA] |
| PQTE | NUMBER(4 não confirmada) | Sim | Quantidade de itens pendentes de entrega | `str(epend->pqte,4)` |
| PQTEVOL | NUMBER | Sim | Quantidade de volumes pendentes | uso literal |
| PVR | NUMBER(15,2 não confirmada) | Sim | Valor da NF/item pendente | uso literal [INFERÊNCIA] |
| PICM | NUMBER(15,2 não confirmada) | Sim | Valor de ICMS relacionado | uso literal [INFERÊNCIA] |
| PRUA | CHAR | Sim | Rua/corredor do depósito onde a mercadoria está armazenada | `cRua := left(EPEND->prua,1)` |
| PBOX | CHAR | Sim | Box/posição de armazenagem | `cBox := EPEND->pbox` |
| PDTNF | DATE | Sim | Data de emissão da NF | uso literal |
| PHRNF | CHAR (hora) | Sim | Hora de emissão da NF | uso literal |
| PDTCOLETA | DATE | Sim | Data agendada/realizada de coleta pelo cliente/transportadora | uso literal |
| PDTENTREG | DATE | Sim | Data de entrega efetiva | uso literal |
| PARQUIVADO | LOGICAL/CHAR | Sim | Indicador de registro arquivado (mercadoria já entregue e registro mantido para histórico) | uso literal [INFERÊNCIA] |
| PBOX / PRUA já listados | — | — | — | — |
| FIL_OPLOG | CHAR | Sim | Filial operacional logística responsável pela expedição | uso literal [INFERÊNCIA] |
| DESCTPENTR | CHAR | Sim | Descrição do tipo de entrega | uso literal [INFERÊNCIA] |
| CPLNBENEF | CHAR | Sim | Complemento do nome do beneficiário/destinatário | uso literal [INFERÊNCIA] |

### Relacionamentos
- PEMP + PFIL + PNF (+ PSERIE) → FRSAID (Nota Fiscal de saída / romaneio) — `frsaid->(DbSeek(str(epend->pemp,1)+epend->pfil+str(epend->pnf,6)+cSerie))`
- PEMP + PFIL + PNF → EPEND6V / TMPEPEND2 (cópias/variantes temporárias criadas por rotinas de volume — ver observações)
- Consultada em conjunto com `SPARAMTO` (parametrização de filial/documento) no fechamento de caixa

### Rotinas .prg relevantes
- `api-expedition.prg` — Baixa de expedição via app do vendedor; remove registros de `EPEND` quando a entrega é confirmada (`DELETE FROM epend WHERE pemp=? AND pfil=? AND pnf=? AND pserie=?`)
- `caixa_lib.prg` / `caixa.prg` / `caixa_at.prg` — Fechamento de caixa/PDV consulta e atualiza `EPEND` no momento da venda de produtos com entrega pendente
- `cor_est3.prg` — Auditoria/correção de estoque cruzando quantidade pendente em `EPEND` com estoque físico e localização (`PRUA`/`PBOX`)
- `cor_nfpend.prg` — Correção de Notas Fiscais pendentes, cruza `EPEND` com `FRSAID`
- `atualiza_qtdetg.prg` — Atualização de quantidade de etiquetas/mercadoria vinculada ao registro pendente
- `basevendas1.prg` — Base de vendas: cria cópia temporária `tmpepend2` a partir da estrutura de `EPEND`
- `cm_most_estoq.prg` — Consulta de estoque/mostruário cruzando `EPEND` com `FRSAID`

### Observações / Inferências assumidas
- Existe divergência entre o comentário de chave em `atualiza_qtdetg.prg`
  (`//STR(PEMP,1)+PFIL+STR(PNF,6)+PCOD`) e o uso majoritário observado em outras rotinas, que emprega `PSERIE` como
  quarto segmento em vez de `PCOD`. Ambos os campos existem na tabela; provavelmente `PCOD` é usado em uma ordem
  alternativa (item a item) enquanto `PSERIE` é usado na ordem "por NF completa" — não foi possível confirmar o
  número exato da ordem de cada variante.
  as rotinas `ganlib5.prg`/`ganlib6.prg` criam DBFs derivados (`EPEND6V`, e uma tabela chamada apenas `"epend"` via
  `DBCREATE(cEPendArq, aEPend, "DBFCDX", .T., "epend")`) que podem ser cópias de arquivamento/volume, não a tabela
  operacional principal — vale investigação adicional se o objetivo for migração 1:1 do schema.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    JCADOC ||--o{ JCOMP : "OCEMP+OCPED = PEMP+PPED (itens do pedido)"
    JCADOC ||--o| JCADOCP : "OCEMP+OCPED (mesmo pedido, estágio pendente)"
    JCADOC }o--|| SCADGER : "OCFOR -> fornecedor"
    JCADOCP }o--|| SCADGER : "OCFOR -> fornecedor"
    JCOMP }o--|| ECADMAT : "PCOD -> produto"

    JNDEB }o--|| SCADGER : "JFORNEC -> fornecedor/patrocinador"
    JNDEB }o--|| JNDEBTP : "JTIPO -> tipo de ND"
    JNDEB }o--|| RB_CONTA : "JRBCONTA -> conta contábil de rebate"
    JNDEB }o--|| FNFSERV : "JNFSERV -> NF de Serviço gerada"
    JNDEB }o--|| CADCLICONTACT : "JCODCONT -> contato do fornecedor"

    ENTLIB }o--|| SCADGER : "CODFOR -> fornecedor"
    ENTLIB }o--|| JCADOC : "PEDIDO/PED_ORIGEM -> pedido de compra"
    ENTLIB ||--o{ DETENTLIB : "CNPJ+NF+DTEMISSAO+SEQNF (detalhe, fora do escopo)"

    RETBOLBRAD }o--|| FRSAID : "EMPRESA+FILIAL+PEDIDO+TABELA -> NF de saída / romaneio"
    RETBOLBRAD }o--|| FCARPED : "EMPRESA+FILIAL+PEDIDO+TABELA -> carga do pedido"

    EPEND }o--|| FRSAID : "PEMP+PFIL+PNF(+PSERIE) -> NF de saída"

    FLIBCRED }o--|| TCREC : "EMP+FILIAL+DOCNUM+SERIE -> título de contas a receber"
    FLIBCRED }o--|| SPARAMTO : "FILLIB -> parametrização de documentos"

    FP_OCORR }o--|| FCPED_CP : "PEMP+PFIL+PPED+PTAB+PFGQ -> pedido de cobrança"
    FP_OCORR }o--|| FC_OCORR : "PCOD -> descrição da ocorrência"

    BLBOLETIM }o--|| BLTIPBOL : "TIPOBOL -> tipo de boletim de avaliação"
    BLBOLETIM ||--o| BLBOLETIMS : "TIPOBOL+CODBOL+ANO+MES+CODFC+TABELA (detalhe -> síntese)"
    BLBOLETIMS }o--|| BLGRUPLINI : "GRUPOLIN -> grupo de linha de produto"
    BLBOLETIMS }o--|| BLBOLCAD : "TIPOBOL+CODBOL -> cadastro do boletim"
    BLBOLETIM }o--|| FP_OCORR : "QTDOCOR (agregação de ocorrências do colaborador, sem FK formal)"
```
