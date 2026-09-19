# Modelo de Dados — Vendas, Comissões, Metas, PDV/Caixa e TEF

> Domínio: VMBASE/VMOBJ (venda/comissão), FFL_COMIS/FMP/FMPBEM/GANREGUA (comissão/campanha/parâmetros), EXTRVEND/CUPON/CUPON_CP (extrato de venda / cupom fiscal ECF), BLMETAS/BLMETADIST/BLCADIND (metas/boletim), AGENDASERV/AGENDANFCP (agendas), TLOJTEF/TLOJTRCX/TLOJFAT/TLOJVF/TLOJVFCP/TEFSITE/TTEFACU/TSITECRED (PDV/caixa/TEF).
>
> Reconstruído por engenharia reversa do código-fonte xHarbour/Harbour (`ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, `Replace`, comentários de negócio). Não existe DDL centralizado; todos os tipos/tamanhos abaixo são **inferidos do uso** salvo indicação contrária. Todas as 22 tabelas estão migradas (ou em migração) para Oracle — confirmado por chamadas `IsTableOracle("<tabela>")` encontradas no código para a maioria delas.
>
> Convenção: campos marcados **[INFERÊNCIA]** não têm confirmação direta (ex.: nenhum `Str()`/`DTOS()` encontrado que comprove o tipo); campos sem a marca foram confirmados por uso aritmético, conversão de data ou comparação de string no código.

---

## VMBASE
**Propósito de negócio:** Tabela-fato central de vendas (linha de item de nota fiscal / pedido). Cada registro representa um item vendido (produto ou serviço) e carrega valores de venda, custo, margem (MB1/MB2/MG1-3), impostos (ICMS/PIS/COFINS), comissão e sinalizadores de fixação de preço. É a base para apuração de comissão de vendedores/gerentes (`vmobj`, `blmetas`), extração de BI, cálculo de encargos financeiros e conciliação com o módulo de serviços (`frserv`) e saída fiscal (`frsaid`). Prefixo de campo `b` = "Base" (venda base).

**Prefixo de campos:** `b` (com exceções: `ccodtabor`, `chorped`, `codorig`, `cred_icms`, `cred_icmst`, `dbt`, `novocanc`, `orivenda`, `p_vfcpufde`, `p_vicmsufd`, `p_vicmsufr`, `pedapi`, `perc_bla`, `perc_cc`, `perc_ufa`, `plano_m1`, `sr_recno`)

**Chave de consulta / índice principal:**
- Ordem 1: `Str(bemp,1) + DtoS(bdt) + btab + Str(bnf,6) + bserie` — empresa+data+tabela(loja)+NF+série (comentário explícito no código: `//01-str(bemp,1)+dtos(bdt)+btab+str(bnf,6)+bserie`)
- Ordem 2: `Str(bemp,1) + bfil + DtoS(bdt) + Str(bnf,6) [+ Str(bped,7) + bcod]` — empresa+filial+data+NF(+pedido+produto), usada para casar com `FRSAID` (semp/sfil/sdtdoc/snumdoc)
- Ordem 3: `Str(bemp,1) + DtoS(bdt) + bcert` — empresa+data+certificado, usada para casar com serviços (`FRSERV.gcert`)
- Ordem 4: `Str(bemp,1) + blja + bprod + DtoS(bdt)` — empresa+loja+produto+data (usada em cálculo de estoque/vendas médias, `edi_svendas.prg`)
- Ordem 5: usada em extrações (`extrai_fl.prg`, `extracao_vendas.prg`), definição exata não localizada no código lido

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| bemp | NUMBER(1) | Não | Código da empresa | Chave de todas as ordens |
| bfil | CHAR(3) | Não | Filial/loja | ganlib3.prg, edi_svendas.prg |
| bdt | DATE | Não | Data da venda/nota | DTOS/uso em ordens |
| btab | CHAR (tabela/loja de venda) | Não | Tabela de preço/loja de venda | Ordem 1 |
| bnf | NUMBER(6) | Sim | Número da nota fiscal | Ordem 1/2 |
| bserie | CHAR(2) [INFERÊNCIA] | Sim | Série da nota fiscal | Ordem 1; comparação `bserie == Right(chave_sap,2)` |
| bped | NUMBER(7) | Sim | Número do pedido | Ordem 2, `ffl_comis`, `fcped_at` |
| bcod | CHAR (código de produto, usa SubStr) | Não | Código do produto vendido (pode iniciar com "99" para item genérico/serviço, ver `codorig`) | extdados.prg, edi_svendas.prg |
| bprod | CHAR [INFERÊNCIA] | Sim | Código do produto (uso paralelo a `bcod`) | lista de campos |
| codorig | CHAR [INFERÊNCIA] | Sim | Código original do produto quando `bcod` começa com "99" (item genérico) | edi_svendas.prg, extdados.prg |
| blinha | CHAR | Sim | Linha de produto (usada em metas/comissão, casa com `vmobj->jlin`) | ganlib3.prg (Bl_CondicaoVmBase) |
| bcert | CHAR [INFERÊNCIA] | Sim | Certificado do serviço (casa com `frserv->gcert`) | Ordem 3 |
| bqte | NUMBER(p,s) | Sim | Quantidade vendida | Str()/aritmética (soma pontos, `fmp->mpts`) |
| bvliq | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor líquido do item | uso em `extdados.prg`, `gan_89.prg` |
| bvrnf | NUMBER(15,2) | Sim | Valor da nota fiscal (valor de venda do item) | encargos.prg, gan_23f.prg (cálculo de MB2) |
| bvrimp | NUMBER(15,2) | Sim | Valor de imposto | encargos.prg |
| bicm | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de ICMS | nome de campo |
| bpis | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de PIS | nome de campo |
| bconfins | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de COFINS | nome de campo |
| bregra_pis | CHAR [INFERÊNCIA] | Sim | Regra/CST de PIS aplicada | nome de campo |
| brsbc_pis | NUMBER [INFERÊNCIA] | Sim | Redução de base de cálculo PIS | nome de campo |
| brsbc_cof | NUMBER [INFERÊNCIA] | Sim | Redução de base de cálculo COFINS | nome de campo |
| brsvr_pis | NUMBER [INFERÊNCIA] | Sim | Valor de reserva/retenção PIS | nome de campo |
| brsvr_cof | NUMBER [INFERÊNCIA] | Sim | Valor de reserva/retenção COFINS | nome de campo |
| breter | NUMBER(p,s) | Sim | % de retenção aplicada sobre margem | ger_vmobj.prg (`bmb2-((breter/100)*bvrnf)`) |
| bcrep | NUMBER(15,2) | Sim | Valor de reposição/custo de reposição | encargos.prg, gan_23f.prg |
| bcrep_avp | NUMBER(15,2) [INFERÊNCIA] | Sim | Custo de reposição "a valor presente" | gan_23f.prg (cálculo BMB2_AVP) |
| bcreps | NUMBER [INFERÊNCIA] | Sim | Variante de custo de reposição (serviços?) | lista de campos |
| bjur | NUMBER(15,2) | Sim | Encargo/juros financeiro do item | encargos.prg |
| benc_cp | NUMBER(15,2) | Sim | Encargo de compra | encargos.prg, gan_23f.prg |
| bfor_av | NUMBER(15,2) | Sim | Valor "fornecedor à vista" | encargos.prg |
| bfor_ped | NUMBER [INFERÊNCIA] | Sim | Referência a pedido de fornecedor | nome de campo |
| bsug | NUMBER(15,2) | Sim | Valor sugerido (fornecedor) | encargos.prg |
| bsug_cpg | NUMBER [INFERÊNCIA] | Sim | Condição de pagamento sugerida | encargos.prg |
| bsug_jrs | NUMBER(15,2) | Sim | Juros sugeridos | encargos.prg |
| brebate | NUMBER(15,2) | Sim | Valor de rebate (retroativo de fornecedor) | gan_23f.prg |
| bmb1 | NUMBER(15,2) [INFERÊNCIA] | Sim | Margem bruta 1 | gan_89.prg |
| bporc_mb1 | NUMBER(8,2) [INFERÊNCIA] | Sim | % de margem bruta 1 | gan_89.prg |
| bmb2 | NUMBER(15,2) | Sim | Margem bruta 2 = `bvrnf - bvrimp - bjur + benc_cp + brebate - bcrep - bcomisr - bftembut` | gan_23f.prg |
| bmb2_avp | NUMBER(15,2) | Sim | MB2 "a valor presente" (usa `bcrep_avp`) | gan_23f.prg |
| bporc_mb2 | NUMBER(8,2) | Sim | % de MB2 sobre `bvrnf` | gan_23f.prg |
| bp_mb2_avp | NUMBER(8,2) | Sim | % de MB2_AVP sobre `bvrnf` | gan_23f.prg |
| bmg | NUMBER [INFERÊNCIA] | Sim | Margem (genérica) | nome de campo |
| bmg1 | NUMBER [INFERÊNCIA] | Sim | Margem 1 | nome de campo |
| bmg2 | NUMBER [INFERÊNCIA] | Sim | Margem 2 | nome de campo |
| bmg3 | NUMBER(15,2) | Sim | Margem 3 | lista numérica confirmada |
| bporc_mg2 | NUMBER(8,2) [INFERÊNCIA] | Sim | % margem 2 | gan_epson.prg |
| bporc_mg3 | NUMBER(8,2) [INFERÊNCIA] | Sim | % margem 3 | nome de campo |
| bftembut | NUMBER(15,2) [INFERÊNCIA] | Sim | Frete embutido | gan_23f.prg |
| bfrete | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de frete | nome de campo |
| bcomis | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de comissão do vendedor | nome de campo |
| bcomisr | NUMBER(15,2) | Sim | Comissão retida/repassada (usada no cálculo de MB2) | gan_23f.prg |
| bcomisouro | NUMBER(15,2) | Sim | Comissão diferenciada "ouro" (campanha) | ganlib5.prg |
| bprdouro | CHAR(1) "S"/"N" | Sim | Indicador de produto "ouro" (campanha de comissão) | ganlib5.prg |
| bfixar_g | NUMBER(15,2) | Sim | Valor de fixação de preço pelo gerente | ganlib5.prg |
| bfixar_v | NUMBER(15,2) | Sim | Valor de fixação de preço pelo vendedor | ganlib5.prg |
| bdesconto | CHAR(1) "S"/"N" | Sim | Indicador se houve desconto (fixação do vendedor > valor praticado) | ganlib5.prg |
| bvenlim | NUMBER(15,2) | Sim | Valor mínimo permitido ao vendedor | gerencial.prg |
| bgerlim | NUMBER(15,2) | Sim | Valor mínimo permitido ao gerente | gerencial.prg |
| bcenlim | NUMBER(15,2) | Sim | Valor mínimo permitido à central de autorização | gerencial.prg |
| btx_autor | NUMBER [INFERÊNCIA] | Sim | Taxa de autorização aplicada | nome de campo |
| btx_desc | NUMBER [INFERÊNCIA] | Sim | Taxa de desconto | nome de campo |
| bprom_cpg | CHAR/NUMBER [INFERÊNCIA] | Sim | Condição de pagamento promocional | gerencial.prg |
| bprom_jrs | NUMBER(15,2) | Sim | Valor de juros promocional | gerencial.prg |
| bprom_mrg | NUMBER(8,2) | Sim | Margem promocional | gerencial.prg |
| bprom_rend | NUMBER(8,2) | Sim | Rentabilidade promocional | gerencial.prg |
| bsangria | NUMBER [INFERÊNCIA] | Sim | Referência a sangria de caixa | nome de campo |
| bgg | NUMBER [INFERÊNCIA] | Sim | Campo não identificado com certeza | nome de campo |
| bgn | NUMBER [INFERÊNCIA] | Sim | Campo não identificado com certeza | nome de campo |
| bcat | CHAR [INFERÊNCIA] | Sim | Categoria do produto | nome de campo |
| bclasse | NUMBER [INFERÊNCIA] | Sim | Classe do produto | nome de campo |
| bcli | CHAR/NUMBER (código de cliente) | Sim | Código do cliente | Ordem indireta (uso com `Frsaid->Scli`) |
| bvend | CHAR (matrícula do vendedor) | Sim | Código do vendedor | ganlib3.prg (Bl_CondicaoVmBase) |
| bcpg | CHAR/NUMBER (condição de pagamento) | Sim | Condição de pagamento | encargos.prg |
| brua | CHAR [INFERÊNCIA] | Sim | Endereço/rua (uso restrito) | nome de campo |
| blja | CHAR [INFERÊNCIA] | Sim | Loja | Ordem 4 (`edi_svendas.prg`) |
| bljp | CHAR [INFERÊNCIA] | Sim | Loja do pedido (variante de `blja`) | nome de campo |
| baxbenef | CHAR/NUMBER | Sim | Código do benefício do plano de assinatura (Fast Prime) | ganlib5.prg (`FCPED_AT->CAXBENEF`) |
| baxplano | CHAR/NUMBER | Sim | Código do plano de assinatura (Fast Prime) | ganlib5.prg, extdados.prg |
| plano_m1 | CHAR/NUMBER [INFERÊNCIA] | Sim | Indicador de plano M1 (garantia estendida?) | gerencial.prg (`RetPlanoM1Gerencial`) |
| bcb_ganho | NUMBER(15,2) | Sim | Cashback ganho (GIVEX) | gerencial.prg |
| bcb_usado | NUMBER(15,2) | Sim | Cashback usado (GIVEX) | gerencial.prg |
| perc_bla | NUMBER(8,2) [INFERÊNCIA] | Sim | % relacionado a "BLA" (boletim/indicador) | nome de campo |
| perc_cc | NUMBER(8,2) [INFERÊNCIA] | Sim | % de "conta corrente"/comissão | nome de campo |
| perc_ufa | NUMBER(8,2) [INFERÊNCIA] | Sim | % relativo a UF de destino (DIFAL) | nome de campo |
| p_vicmsufd | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor ICMS UF destino (DIFAL) | nome de campo |
| p_vicmsufr | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor ICMS UF remetente (DIFAL) | nome de campo |
| p_vfcpufde | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor FCP UF destino (DIFAL) | nome de campo |
| cred_icms | NUMBER(15,2) [INFERÊNCIA] | Sim | Crédito de ICMS | nome de campo |
| cred_icmst | NUMBER(15,2) [INFERÊNCIA] | Sim | Crédito de ICMS-ST | nome de campo |
| dbt | DATE [INFERÊNCIA] | Sim | Data alternativa (usada em `OrdScope`, possivelmente cópia/limite de `bdt`) | gan_89.prg |
| dtos(bdt) usada 2x | — | — | — | — |
| novocanc | LOGICAL | Sim | Indicador do "novo cancelamento" (regra de negócio Projeto R2) | gerencial.prg |
| orivenda | CHAR [INFERÊNCIA] | Sim | Origem da venda (canal) | nome de campo |
| pedapi | LOGICAL | Sim | Indicador de pedido originado via API | gerencial.prg |
| chorped | CHAR (HH:MM) [INFERÊNCIA] | Sim | Hora do pedido | extdados.prg |
| ccodtabor | CHAR [INFERÊNCIA] | Sim | Código de tabela de origem (tabela original antes de conversão) | extdados.prg |
| sr_recno | NUMBER [INFERÊNCIA] | Sim | Recno espelhado (controle técnico de sincronismo DBF↔Oracle) | lista de campos, padrão observado em outras tabelas (`fmpbem->sr_recno`) |

### Relacionamentos
- `bemp+bfil+bdt+bnf(+bped+bcod)` → `FRSAID.(semp+sfil+sdtdoc+snumdoc(+sped+rscod))` — nota fiscal de saída
- `bemp+bdt+bcert` → `FRSERV.(gemp+gdtvengar+gcert)` — item de serviço/garantia
- `blinha` → `VMOBJ.jlin` / `BLMETAS.codsubind` — linha de produto para apuração de metas/comissão
- `bvend` → `GANSENHA`/`SCADGER` — vendedor (usuário do sistema)
- `bped+btab` → `FCPED_AT.(ccodcli+...)` / `FCARPED` — pedido de venda
- `bcli` → cadastro de cliente (`SCADGER`/tabela de clientes)
- `baxplano/baxbenef` → cadastro de plano/benefício "Fast Prime"

### Rotinas .prg relevantes
- `ganlib3.prg` (`Bl_ApuraVmBase`, `Bl_CondicaoVmBase`) — motor de apuração de comissão/indicadores por vendedor/linha, percorre VMBASE por ordem calculada dinamicamente (`nOrderVmBase`)
- `extr_vmbase_dia.prg` / `extracao_vendas.prg` / `extrai_fl.prg` — extração diária de vendas para BI/relatórios
- `gerencial.prg` — atualização de campos de margem/fixação de preço (BFIXAR_G/V, BCOMISOURO, BPROM_*, cashback GIVEX)
- `encargos.prg` — cálculo/rateio de encargos financeiros (BJUR, BENC_CP, BFOR_AV, BSUG_*)
- `gan_23f.prg` — recálculo de MB2/MB2_AVP após rebate retroativo
- `caixa_lib.prg` / `caixa_lib_old.prg` — baixa de serviço agendado a partir de VMBASE (ordem 3, chave `gemp+gdtvengar+gcert`)
- `bi_carga_lancamentos.prg` / `bi_exporta_servicos.prg` — integração/exportação para sistemas de BI/billing
- `ger_vmobj.prg` — consumidor de VMBASE para alimentar `VMOBJ` (realizado vs. objetivo)

### Observações / Inferências assumidas
- Não há DDL formal; tipos numéricos de valores monetários assumidos como `NUMBER(15,2)` por convenção observada em outras tabelas do sistema (não confirmado por precisão real do Oracle).
- `bcod` e `bprod` parecem ser o mesmo conceito (código de produto) usados em contextos ligeiramente diferentes no código-fonte; não foi possível confirmar se são o mesmo campo físico ou dois campos distintos — tratados como campos distintos por precaução.
- Tabela está em processo de migração DBF→Oracle (`lVmbaseOracle` / `IsTableOracle("vmbase")`), o que explica a existência de rotinas paralelas de leitura via `Query(...)` SQL e via `DbSeek` nativo.

---

## VMOBJ
**Propósito de negócio:** Acumulador mensal de "objetivo vs. realizado" por vendedor/linha de produto/tabela (loja), usado no cálculo de atingimento de metas de comissão. Alimentado a partir de `VMBASE` (soma de `bvrnf` em `jreal`, soma de `bmb2` em `jrealmg`) e comparado com o objetivo (`jobj`) cadastrado.

**Prefixo de campos:** `j`

**Chave de consulta / índice principal:** `Str(jemp,1) + jtip + jmesano + jtab + jlin` (montada em partes: `jemp` (1) + tipo "C"/loja (`jtip`) + `jmesano` (mês/ano) + `jtab` + `jlin`) — ver `ger_vmobj.prg` e `gan_abce.prg`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| jemp | NUMBER(1) | Não | Empresa | `Str(nfir,1)` na chave |
| jtip | CHAR(1) | Não | Tipo do registro: "C" = corporativo, ou código de loja | ger_vmobj.prg |
| jmesano | CHAR(6) [INFERÊNCIA] | Não | Mês/ano de referência (AAAAMM) | ger_vmobj.prg |
| jtab | CHAR | Não | Tabela de preço/loja | ger_vmobj.prg |
| jlin | CHAR(6) | Não | Linha de produto | ger_vmobj.prg, `padr(jlin,6)` em blmetas |
| jcodtabor | CHAR [INFERÊNCIA] | Sim | Código de tabela de origem | lista de campos |
| jobj | NUMBER(15,2) | Sim | Valor objetivo (meta) de venda | ger_vmobj.prg (`jreal*100/jobj`) |
| jreal | NUMBER(15,2) | Sim | Valor realizado (acumulado de `vmbase->bvrnf`) | ger_vmobj.prg |
| jating | NUMBER(8,2) | Sim | % de atingimento = `truncar(jreal*100/jobj,6)` | ger_vmobj.prg |
| jobjmg | NUMBER(15,2) [INFERÊNCIA] | Sim | Objetivo de margem | nome de campo (par de `jobj`) |
| jrealmg | NUMBER(15,2) | Sim | Margem realizada (acumulado de `vmbase->bmb2`) | ger_vmobj.prg |
| jrealmgsem | NUMBER(15,2) | Sim | Margem realizada "sem" retenção = `jrealmg + (bmb2 - (breter/100)*bvrnf)` | ger_vmobj.prg |

### Relacionamentos
- `jemp+jtab+jlin` → `VMBASE.(bemp+btab+blinha)` — origem dos valores acumulados
- `jlin+jtab` (via `codindic+jlin+ano+mes+jtab`) → `BLMETAS.(codindic+codsubind+ano+mes+tabela)` — meta cadastrada por indicador
- `jtip` relacionado a vendedor/loja para segmentar apuração de comissão

### Rotinas .prg relevantes
- `ger_vmobj.prg` — rotina principal que recalcula `jreal`/`jrealmg`/`jating` a partir de `VMBASE`
- `ganlib3.prg` (`Bl_ApuraVmBase`) — usa `vmobj->jlin`/`jtab` para casar com `blmetas` na apuração de indicadores
- `gan_abce.prg` — apuração de metas por linha/produto usando `VMOBJ`

### Observações / Inferências assumidas
- `jmesano` inferido como CHAR(6) por ser concatenado diretamente em chaves de string sem função `Str()`/`DTOS()` explícita no trecho lido.
- Não foi encontrado `DbCreate` local — tabela persistente (Oracle).

---

## FFL_COMIS
**Propósito de negócio:** Tabela de "de-para" (redistribuição/transferência) de comissão entre pedidos/tabelas, usada em cenários de comissão mista ou transferência de item entre pedidos (ex.: troca de pedido, cross-selling). Guarda o valor de comissão de origem (`lcomis_de`) e destino (`lcomis_pa`) associados a um vendedor.

**Prefixo de campos:** `l`

**Chave de consulta / índice principal:** Não indexada por chave própria nos trechos localizados; é lida sequencialmente e seus campos são usados para montar chaves de busca em outras tabelas (`fcarp_cp`, `fcped_at`, `frserv`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| lemp | NUMBER(1) | Não | Empresa | `Str(ffl_comis->lemp,1)` |
| lcod | CHAR [INFERÊNCIA] | Sim | Código do registro/produto | lista de campos |
| lcodven | CHAR (matrícula vendedor) | Sim | Código do vendedor | gan_abce.prg (`DbSeek(ffl_comis->lcodven)` em `gansenha`/`scadger`) |
| ltipo | CHAR [INFERÊNCIA] | Sim | Tipo de transferência de comissão | nome de campo |
| lfil_de | CHAR(3) | Sim | Filial de origem | ganlib2.prg |
| lped_de | NUMBER(7) | Sim | Pedido de origem | ganlib2.prg |
| ltab_de | CHAR | Sim | Tabela/loja de origem | ganlib2.prg |
| lcomis_de | NUMBER(15,2) | Sim | Valor de comissão de origem | gan_abce.prg (`PERC_DE := lcomis_de*100/nValorProd`) |
| lfil_para | CHAR(3) | Sim | Filial de destino | ganlib3.prg |
| lped_para | NUMBER(7) | Sim | Pedido de destino | ganlib3.prg |
| ltab_para | CHAR | Sim | Tabela/loja de destino | ganlib3.prg |
| lcomis_pa | NUMBER(15,2) | Sim | Valor de comissão de destino | gan_abce.prg |

### Relacionamentos
- `lemp+lfil_de+lped_de+ltab_de` → `FCARP_CP` / `FRSERV.(gemp+gfil+gped+gtabvnd via ordem 8)` — pedido/serviço de origem
- `lemp+lfil_para+lped_para+ltab_para` → `FCPED_AT` — pedido de destino
- `lcodven` → `GANSENHA`/`SCADGER` — vendedor

### Rotinas .prg relevantes
- `gan_abce.prg` — cálculo de comissão mista (`PERC_DE`, `VLR_DE`, `PERC_PARA`, `VLR_PARA`)
- `ganlib2.prg` — validação de existência do pedido de origem em `FCARP_CP`
- `ganlib3.prg` — transferência de comissão entre pedidos (origem/destino) e casamento com `FRSERV` (ordem 8)

### Observações / Inferências assumidas
- Não foi localizado `DbSetOrder`/`DbSeek` na própria `FFL_COMIS` — parece ser percorrida sequencialmente (possível tabela pequena, tipo "fila de transferências pendentes").

---

## FMP
**Propósito de negócio:** Cadastro de campanhas de pontuação (bônus/incentivo) por produto e tabela de preço, com vigência (`mdtin`/`mdtend`), margem mínima exigida (`mmarg`), pontos por unidade vendida (`mpts`) e cota. Usada na apuração de campanhas de vendas (ex.: campanha de pontos por vendedor).

**Prefixo de campos:** `m`

**Chave de consulta / índice principal:** Percorrida sequencialmente/filtrada por `mcod` (produto) + `mtab` (tabela); não foi localizado `DbSetOrder`/`DbSeek` explícito — leitura via `SKIP`/condição em laço (`campanha_apur.prg`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| mcampanha | CHAR/NUMBER | Sim | Código da campanha (casa com `fcamp->ccodigo`) | campanha_apur.prg |
| mcod | CHAR (código de produto) | Sim | Código do produto participante da campanha | campanha_apur.prg, gan_epson.prg |
| mtab | CHAR | Sim | Tabela de preço/loja | campanha_apur.prg |
| mdtin | DATE | Sim | Data de início de vigência | campanha_apur.prg (`vmbase->bdt>=fmp->mdtin`) |
| mdtend | DATE | Sim | Data de fim de vigência | campanha_apur.prg |
| mmarg | NUMBER(8,2) | Sim | Margem mínima exigida (% MG2) para pontuar | campanha_apur.prg (`nPorc_Mg2<fmp->mmarg`) |
| mpts | NUMBER(15,2) | Sim | Pontos por unidade vendida | campanha_apur.prg (`vmbase->bqte*fmp->mpts`) |
| mcota | NUMBER [INFERÊNCIA] | Sim | Cota da campanha | gan_epson.prg (comentário) |

### Relacionamentos
- `mcod+mtab` → `VMBASE.(bcod+btab)` — item de venda elegível à campanha
- `mcampanha` → `FCAMP.ccodigo` — cadastro da campanha

### Rotinas .prg relevantes
- `campanha_apur.prg` — apuração de pontos de campanha por item vendido
- `gan_epson.prg` — relatório de apuração/impressão de pontuação de campanha

### Observações / Inferências assumidas
- Tabela pequena de parâmetros de campanha; não há evidência de índice formal — leitura tipicamente feita com a tabela já posicionada/filtrada por outra rotina externa.

---

## FMPBEM
**Propósito de negócio:** Cadastro de NCMs sujeitos à "MP do Bem" (Medida Provisória de benefício fiscal federal para bens de informática/PIS-COFINS), com vigência, valor máximo do benefício e indicadores de caracterização/PPB/monitoramento exigidos pela legislação (Lei de Informática — Zona Franca de Manaus). Usado na tributação de notas complementares.

**Prefixo de campos:** sem prefixo fixo (nomes descritivos: `ncm`, `dtini`, `dtfim`, `vr_maximo`, `ver_*`, `cst_piscof`, `usr_*`, `dt_*`, `hr_*`, `sr_recno`)

**Chave de consulta / índice principal:** Ordem 1 = `NCM + DTOS(DTINI)` (confirmado em `caixa_at.prg`, `gan_1.prg`, `ganlib3.prg` — usado também para casar com `FMPBEM_CP`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ncm | CHAR(8) [INFERÊNCIA] | Não | Código NCM do produto | Ordem 1; "Cadastro de NCM's para a MP do Bem" (gan_1.prg) |
| dtini | DATE | Não | Data de início de vigência do benefício | gan_1.prg |
| dtfim | DATE | Sim | Data de fim de vigência | gan_1.prg |
| vr_maximo | NUMBER(15,2) | Sim | Valor máximo do bem para enquadramento no benefício | gan_1.prg (`Transform(FMPBEM->VR_MAXIMO,"@E 99,999.99")`) |
| ver_caract | CHAR(1) "S"/"N" | Sim | Indicador de "verificação de caracterização" exigida | gan_1.prg |
| ver_ppb | CHAR(1) "S"/"N" | Sim | Indicador de "verificação de PPB" (Processo Produtivo Básico) exigida | gan_1.prg |
| ver_monit | CHAR(1) "S"/"N" | Sim | Indicador de "verificação de monitoramento" exigida | gan_1.prg |
| cst_piscof | CHAR(3) | Sim | Código CST de PIS/COFINS aplicável | gan_1.prg |
| dt_incl | DATE [INFERÊNCIA] | Sim | Data de inclusão do registro | padrão de auditoria (dt_incl/hr_incl/usr_incl) |
| hr_incl | CHAR [INFERÊNCIA] | Sim | Hora de inclusão | idem |
| usr_incl | CHAR [INFERÊNCIA] | Sim | Usuário de inclusão | idem |
| dt_alt | DATE [INFERÊNCIA] | Sim | Data de última alteração | idem |
| hr_alt | CHAR [INFERÊNCIA] | Sim | Hora de última alteração | idem |
| usr_alt | CHAR [INFERÊNCIA] | Sim | Usuário de última alteração | idem |
| sr_recno | NUMBER [INFERÊNCIA] | Sim | Recno espelhado (controle técnico de sincronismo) | padrão observado |

### Relacionamentos
- `ncm+dtini` → `FMPBEM_CP.(ncm+dtos(dtini))` — tabela complementar (não pertence a este domínio)
- `ncm` → produto/nota complementar (aplicação do benefício fiscal na emissão de NF complementar em `ganlib3.prg`)

### Rotinas .prg relevantes
- `gan_1.prg` (`MP_Bem_Cad_NCM`) — cadastro de NCMs elegíveis à MP do Bem
- `ganlib3.prg` — aplicação do benefício em emissão de nota fiscal complementar
- `caixa_at.prg` — consulta de NCM no PDV (`ecadncm->codncm`)

### Observações / Inferências assumidas
- Tabela de parametrização fiscal cadastral, baixo volume, com padrão de auditoria (inclusão/alteração) comum a cadastros do sistema.

---

## GANREGUA
**Propósito de negócio:** Tabela genérica de parâmetros do sistema no modelo chave/valor ("régua" de configuração), equivalente a um `SX6`/parâmetro de sistema. Usada para armazenar flags de controle de rotina (ex.: `_BLOQCAIXADT_RETRO`, `BLOCKPACK`, `_TEMPO_VIDA_PEDLOJ`, `_MGMAIL`, `_CONTR_NOTAS_DUPL`, `_BCODEB`) lidos por dezenas de rotinas do sistema.

**Prefixo de campos:** `r`

**Chave de consulta / índice principal:** Ordem 1 = `RVAR` (nome do parâmetro, `PadR(...,20)`); Ordem 2 = `RVALOR` (valor, usado para busca reversa, ex. localizar por usuário armazenado em `RVALOR`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| rvar | CHAR(20) | Não | Nome/chave do parâmetro (ex.: "BLOCKPACK", "_BLOQCAIXADT_RETRO") | Ordem 1, `PadR(cNomeRegua,20)` |
| rvalor | CHAR(20) [INFERÊNCIA] | Sim | Valor do parâmetro (texto livre, pode conter múltiplos registros por `rvar` — comportamento de lista) | Ordem 2, uso em laços `do while ... rvar == chave` |

> Nota: o campo `PROCQTDRPS` citado em comentários (`rpsgera.prg`) **não é um campo físico** — é a chave `RVAR` de um registro específico (ex.: `RVAR="PROCQTDRPS"`, `RVALOR=<quantidade>`), consistente com o padrão chave/valor da tabela.

### Relacionamentos
- Tabela de parâmetros consumida transversalmente; não possui FK direta. Referenciada indiretamente por dezenas de rotinas (`blockpack.prg`, `clean_sprog_cpu.prg`, `desbloqfechamcaixa.prg`, `email_cron.prg`, `dailymailmg.prg`, `contr_notas_duplicadas.prg`, `cria_regua_tabflife.prg`).

### Rotinas .prg relevantes
- `desbloqfechamcaixa.prg` — parâmetro `_BLOQCAIXADT_RETRO` (bloqueio de fechamento de caixa retroativo)
- `blockpack.prg` — parâmetro `BLOCKPACK`
- `altera_tempvidaped.prg` — parâmetro `_TEMPO_VIDA_PEDLOJ`
- `contr_notas_duplicadas.prg` — parâmetro `_CONTR_NOTAS_DUPL`
- `dailymailmg.prg` / `email_cron.prg` — lista de destinatários de e-mail por régua
- `clean_sprog_cpu.prg` — limpeza de processos por usuário armazenado em `RVALOR`

### Observações / Inferências assumidas
- Um mesmo `RVAR` pode ter múltiplos registros (lista de valores) — confirmado pelo padrão `do while alltrim(rvar)==chave ... aadd(...,rvalor) ... skip`.
- Tamanho de `RVALOR`/`RVAR` como CHAR(20) inferido de `PadR(...,20)` — pode haver truncamento em valores maiores.

---

## EXTRVEND
**Propósito de negócio:** Extrato consolidado de vendas por vendedor (venda de produto, venda/cancelamento de serviço Fast Life, devolução), usado para cálculo de comissão mista e para integração com marketplace/seller (API de terceiros). Um registro por evento de venda/serviço/devolução do vendedor.

**Prefixo de campos:** `e`

**Chave de consulta / índice principal:** Ordem 2 = `EVEND + PadR(ETIPO,10) + DTOS(EDTNF)` (vendedor + tipo + data), confirmado em `api-seller.prg` e `ger_extrvend.prg`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| eemp | NUMBER(1) [INFERÊNCIA] | Sim | Empresa | padrão de prefixo `e` |
| efil | CHAR(3) [INFERÊNCIA] | Sim | Filial | padrão de prefixo `e` |
| efilentr | CHAR(3) [INFERÊNCIA] | Sim | Filial de entrega | nome de campo |
| efilvf | CHAR(3) [INFERÊNCIA] | Sim | Filial da venda futura | nome de campo |
| evend | CHAR (matrícula vendedor) | Não | Código do vendedor | Ordem 2 |
| etipo | CHAR(10) | Não | Tipo de evento (ex.: `TIPO_SRV_FLIFE`, `TIPO_SRV_CAN_FL`, `TIPO_VDA_FLIFE`, `TIPO_DEV_FLIFE`, "VENDAS", "VF", "MF", "LISTA" — ver `extrato_vendedor.ch`) | Ordem 2; gan_abce.prg, ganlib2.prg |
| etipdoc | CHAR [INFERÊNCIA] | Sim | Tipo de documento | api-seller.prg (`documentType`) |
| edtnf | DATE | Não | Data da nota fiscal/evento | Ordem 2 |
| ecli | CHAR/NUMBER [INFERÊNCIA] | Sim | Cliente | nome de campo |
| ecod | CHAR [INFERÊNCIA] | Sim | Código do produto/serviço | nome de campo |
| eunit | NUMBER(15,2) | Sim | Valor unitário do item (acumulado em `valorserv`/`valorprod`) | gan_abce.prg |
| eqte | NUMBER [INFERÊNCIA] | Sim | Quantidade | nome de campo |
| elinha | CHAR [INFERÊNCIA] | Sim | Linha de produto | api-seller.prg (`productLine`) |
| enf | NUMBER(6) [INFERÊNCIA] | Sim | Número da nota fiscal | nome de campo |
| enfdv | NUMBER [INFERÊNCIA] | Sim | NF de devolução | nome de campo |
| enfvf | NUMBER [INFERÊNCIA] | Sim | NF de venda futura | nome de campo |
| eserie | CHAR(2) [INFERÊNCIA] | Sim | Série da nota fiscal | nome de campo |
| etab | CHAR [INFERÊNCIA] | Sim | Tabela/loja | nome de campo |
| ecpgto | CHAR/NUMBER [INFERÊNCIA] | Sim | Condição de pagamento | nome de campo |
| ecomis | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de comissão | nome de campo |
| ecom_mista | LOGICAL [INFERÊNCIA] | Sim | Indicador de comissão mista | ligado ao contexto "Comissao Mista" (gan_abce.prg) |
| eextra | CHAR/NUMBER [INFERÊNCIA] | Sim | Campo extra (não identificado) | nome de campo |
| epaics | CHAR/NUMBER [INFERÊNCIA] | Sim | Campo não identificado (possível "país" ou código auxiliar) | nome de campo |
| eservcj | CHAR/NUMBER [INFERÊNCIA] | Sim | Serviço conjugado (venda casada) | nome de campo |
| echave | CHAR | Sim | Chave textual do evento (primeiros 10 caracteres = certificado do serviço) | ger_extrvend.prg (`Left(extrvend->echave,10)=frserv->gcert`) |
| echavesap | CHAR [INFERÊNCIA] | Sim | Chave de referência no SAP | nome de campo |

### Relacionamentos
- `evend` → `GANSENHA`/`SCADGER` — vendedor
- `echave` (10 primeiros caracteres) → `FRSERV.gcert` — certificado de serviço
- `evend+etipo+edtnf` → `FRSERV.(gvend+gdtvengar)` — casamento por vendedor/data/tipo
- Consumida por `api-seller.prg` para expor vendas do vendedor a marketplace/seller externo

### Rotinas .prg relevantes
- `ger_extrvend.prg` — geração/atualização do extrato de vendas do vendedor
- `gan_abce.prg` — cálculo de comissão mista a partir dos tipos de evento
- `api-seller.prg` — exposição do extrato via API para integração de marketplace/seller
- `ganlib2.prg` — regras de negócio por `etipo` ("VENDAS", "VF", "MF", "LISTA")

### Observações / Inferências assumidas
- Muitos campos são inferidos apenas pelo nome/prefixo por baixo volume de ocorrências no código lido (tabela pouco referenciada fora de `ger_extrvend.prg`/`api-seller.prg`/`gan_abce.prg`).
- Constantes de `etipo` (`TIPO_SRV_FLIFE`, etc.) vêm do include `extrato_vendedor.ch`, não lido neste levantamento — valores exatos não confirmados.

---

## CUPON
**Propósito de negócio:** Cabeçalho do cupom fiscal emitido no PDV (ECF — Emissor de Cupom Fiscal — e, mais recentemente, NFC-e). Contém dados do cliente, totais, impostos, controle de impressora fiscal (COO/CRO/CCF) e status de emissão de NFC-e/SAT. É o documento fiscal de venda no caixa da loja.

**Prefixo de campos:** `u`

**Chave de consulta / índice principal:** Ordem 1 = `Str(uemp,1) + ufil + Str(unum,6)[+ série]` — empresa+filial+número do cupom (confirmado em `caixa_ecf.prg`, `caixa_lib.prg`: `frsaid->(DbSeek(cupon->(Str(uemp,1)+ufil+Str(unum,6))))`). Uma ordem adicional é indexada por data (`dtos(data)+emp+fil+numdoc`, ver `caixa_lib.prg:28082`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| uemp | NUMBER(1) | Não | Empresa | Ordem 1 |
| ufil | CHAR(3) | Não | Filial/loja | Ordem 1 |
| unum | NUMBER(6) | Não | Número do cupom fiscal (= número da NF/documento) | Ordem 1 |
| uip | NUMBER(3) [INFERÊNCIA] | Sim | Sequencial/item de pedido do cupom (usado para casar com `cupon_cp->nip`) | caixa_lib.prg (`cupon_cp->(dbseek(...+str(cupon->uip,3)))`) |
| userieimp | CHAR [INFERÊNCIA] | Sim | Série da impressora fiscal (ou "ÁREA DE TREINAMENTO" quando ECF desativado) | caixa_at.prg |
| uped | NUMBER(7) | Sim | Número do pedido | caixa_ecf.prg |
| utab | CHAR | Sim | Tabela/loja de venda | caixa_ecf.prg |
| uvend | CHAR (matrícula vendedor) | Sim | Vendedor | lista de campos |
| ucpg | CHAR/NUMBER | Sim | Condição de pagamento (casa com `tcpg_ven`) | caixa_ecf.prg |
| ufpg | CHAR/NUMBER [INFERÊNCIA] | Sim | Forma de pagamento | nome de campo |
| ucli | CHAR/NUMBER | Sim | Código do cliente | nome de campo |
| ucgc | CHAR(14) [INFERÊNCIA] | Sim | CNPJ do cliente | nome de campo |
| ucpf | CHAR(11) [INFERÊNCIA] | Sim | CPF do cliente | nome de campo |
| ucrg | CHAR [INFERÊNCIA] | Sim | RG do cliente | nome de campo |
| uinsc | CHAR [INFERÊNCIA] | Sim | Inscrição estadual do cliente | nome de campo |
| unom | CHAR | Sim | Nome do cliente | nome de campo |
| uender | CHAR | Sim | Endereço do cliente | nome de campo |
| ubair | CHAR | Sim | Bairro do cliente | nome de campo |
| ucid | CHAR | Sim | Cidade do cliente | nome de campo |
| uuf | CHAR(2) | Sim | UF do cliente | nome de campo |
| ucep | CHAR(8) | Sim | CEP do cliente | caixa_at.prg (`cupon->UCEP with scadger->rcep`) |
| utel | CHAR | Sim | Telefone do cliente | caixa_at.prg (`cupon->utel with scadger->rtel`) |
| upref | CHAR [INFERÊNCIA] | Sim | Prefixo (copiado de `scadger->rpref`) | caixa_at.prg |
| uip (dup.) | — | — | ver acima | — |
| ues | CHAR(2) [INFERÊNCIA] | Sim | UF adicional (possível duplicidade/campo legado de `uuf`) | nome de campo |
| uhora | CHAR(HH:MM:SS) [INFERÊNCIA] | Sim | Hora de emissão do cupom | nome de campo |
| udtcp | DATE | Sim | Data do cupom | caixa_lib.prg (`dtos(cupon->udtcp)`) |
| udtentr | DATE [INFERÊNCIA] | Sim | Data de entrada (relacionada a `snfentr`) | nome de campo |
| unat | CHAR [INFERÊNCIA] | Sim | Natureza da operação (descrição) | nome de campo |
| unop | CHAR [INFERÊNCIA] | Sim | Código da natureza da operação | nome de campo |
| utot | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor total do cupom | nome de campo |
| uvrmerc | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor da mercadoria | nome de campo |
| uvrfret | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor do frete | nome de campo |
| udescon | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de desconto | nome de campo |
| uencargos | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de encargos | nome de campo |
| uicm | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de ICMS | nome de campo |
| uipi | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de IPI | nome de campo |
| ubcicm | NUMBER(15,2) [INFERÊNCIA] | Sim | Base de cálculo do ICMS | nome de campo |
| ubcipi | NUMBER(15,2) [INFERÊNCIA] | Sim | Base de cálculo do IPI | nome de campo |
| utribut | CHAR [INFERÊNCIA] | Sim | Situação tributária | nome de campo |
| utribncm | CHAR [INFERÊNCIA] | Sim | Tributação por NCM | nome de campo |
| utransp | CHAR [INFERÊNCIA] | Sim | Transportadora | nome de campo |
| uvol | NUMBER [INFERÊNCIA] | Sim | Volumes | nome de campo |
| uobs1..uobs4 | CHAR | Sim | Observações livres (1 a 4) | nome de campo |
| ugnf | CHAR/NUMBER [INFERÊNCIA] | Sim | Número global da nota fiscal | nome de campo |
| ugrdtot | NUMBER(15,2) [INFERÊNCIA] | Sim | Grande total (acumulado ECF) | nome de campo |
| ucrz | NUMBER [INFERÊNCIA] | Sim | Contador de Redução Z (ECF) | nome de campo |
| ucro | NUMBER | Sim | Contador de Ordem de Operação — CRO (ECF) | caixa_at.prg (`cupon->ucro := nCRO`) |
| uccf | NUMBER [INFERÊNCIA] | Sim | Contador de Cupom Fiscal — CCF (ECF) | nome de campo |
| un_ext | NUMBER | Sim | COO — Contador de Ordem de Operação do ECF | caixa_at.prg (`cupon->un_ext := nCOO`) |
| un_status | CHAR [INFERÊNCIA] | Sim | Status do cupom | nome de campo |
| unfparq | CHAR [INFERÊNCIA] | Sim | Nome do arquivo de NFC-e/SAT gerado | nome de campo |
| unfpprot | CHAR [INFERÊNCIA] | Sim | Protocolo de autorização de NFC-e | nome de campo |
| unfpseq | NUMBER [INFERÊNCIA] | Sim | Sequencial de NFC-e | nome de campo |
| unfpstatus | CHAR [INFERÊNCIA] | Sim | Status de autorização de NFC-e | nome de campo |
| user_ | CHAR [INFERÊNCIA] | Sim | Usuário operador do PDV | nome de campo |
| urec | CHAR(1) | Sim | Tipo de registro (ex.: "C") | caixa_at.prg |
| enum_caixa | CHAR(4) | Sim | Número do caixa/terminal PDV | caixa_at.prg (`cupon->enum_caixa := "0001"`) |
| scanc | LOGICAL [INFERÊNCIA] | Sim | Indicador de cancelamento do cupom | nome de campo (prefixo `s` atípico) |
| snfentr | NUMBER [INFERÊNCIA] | Sim | Nota fiscal de entrada relacionada (prefixo `s` atípico, possível campo legado) | nome de campo |

### Relacionamentos
- `uemp+ufil+unum` → `FRSAID.(semp+sfil+snumdoc)` — nota fiscal de saída correspondente
- `uemp+ufil+unum+uip` → `CUPON_CP.(nemp+nfil+nnum+nip)` — itens do cupom
- `uemp+ufil+uped+utab` → `FCPED_AT`/`FCPGMULT` — pedido e condições de pagamento múltiplo
- `utab` → `GANEMP` — dados da empresa/loja emissora
- `ucpg` → `TCPG_VEN` — tabela de condições de pagamento

### Rotinas .prg relevantes
- `caixa_ecf.prg` — emissão do cupom fiscal no PDV (ECF)
- `caixa_lib.prg` / `caixa_lib_old.prg` — baixa/consulta de cupom e itens, integração com `FRSAID`/`EMOV`
- `caixa_at.prg` — atualização de campos de controle ECF (COO/CRO, dados do cliente)
- `ganlib4.prg` / `nfp_ecf.prg` — emissão/consulta complementar de cupom
- `sintegra.prg` — extração fiscal (SINTEGRA) a partir de `CUPON`/`CUPON_CP`
- `safx_manual.prg` — correção manual de vínculo cupom↔item de serviço (`FRSCOMP`)

### Observações / Inferências assumidas
- Grande parte dos campos fiscais/cliente (endereço, impostos) não teve uso direto localizado no código lido (apenas leitura/gravação simples) — tipos inferidos por convenção de nomenclatura fiscal brasileira.
- `scanc`/`snfentr` fogem ao padrão de prefixo `u` da tabela — possivelmente campos adicionados posteriormente sem seguir a convenção original.

---

## CUPON_CP
**Propósito de negócio:** Itens (linhas de produto) do cupom fiscal `CUPON` — um registro por item vendido no cupom, com quantidade, valor unitário, desconto e tributos do item.

**Prefixo de campos:** `n`

**Chave de consulta / índice principal:** Ordem 1 = `Str(nemp,1) + nfil + Str(nnum,6) + Str(nip,3)` (empresa+filial+número do cupom+item) — confirmado em `caixa_lib.prg`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| nemp | NUMBER(1) | Não | Empresa | Ordem 1 |
| nfil | CHAR(3) | Não | Filial | Ordem 1 |
| nnum | NUMBER(6) | Não | Número do cupom (FK para `CUPON.unum`) | Ordem 1 |
| nip | NUMBER(3) | Não | Item/sequencial do cupom (FK para `CUPON.uip`) | Ordem 1 |
| nped | NUMBER(7) [INFERÊNCIA] | Sim | Pedido | nome de campo |
| ntab | CHAR [INFERÊNCIA] | Sim | Tabela/loja | nome de campo |
| nprod | CHAR (código de produto) | Sim | Código do produto | caixa_lib.prg (`cupon_cp->nprod`) |
| nqte | NUMBER(15,3) [INFERÊNCIA] | Sim | Quantidade | nome de campo |
| nunit | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor unitário | nome de campo |
| nunid | CHAR [INFERÊNCIA] | Sim | Unidade de medida | nome de campo |
| nvr | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor total do item | nome de campo |
| ndesc | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de desconto do item | nome de campo |
| ndesunit | NUMBER(15,2) [INFERÊNCIA] | Sim | Desconto unitário | nome de campo |
| ndespsrv | NUMBER(15,2) [INFERÊNCIA] | Sim | Despesa de serviço | nome de campo |
| nencunit | NUMBER(15,2) [INFERÊNCIA] | Sim | Encargo unitário | nome de campo |
| nicm | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de ICMS do item | nome de campo |
| nip (dup) | NUMBER [INFERÊNCIA] | Sim | (ver acima) | — |
| ntip | CHAR [INFERÊNCIA] | Sim | Tipo do item | nome de campo |
| ncli | CHAR/NUMBER | Sim | Cliente do item (atualizado via `Query("UPDATE CUPON_CP SET NCLI=...")`) | caixa_lib.prg |
| ncodtot | CHAR/NUMBER [INFERÊNCIA] | Sim | Código totalizador | nome de campo |

### Relacionamentos
- `nemp+nfil+nnum+nip` → `CUPON.(uemp+ufil+unum+uip)` — cabeçalho do cupom
- `nemp+nfil+nprod+...` → `EMOV` — movimento de estoque relacionado (Projeto CheckOut)
- `nprod` → cadastro de produto

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — geração/baixa de itens do cupom e integração com estoque (`EMOV`)
- `ganlib4.prg`, `nfp_ecf.prg` — emissão de cupom com itens
- `sintegra.prg` — extração fiscal

### Observações / Inferências assumidas
- Ordem consultada por SQL direto (`SELECT * FROM CUPON_CP WHERE NEMP=? AND NFIL=? AND NNUM=? AND NIP=? ORDER BY NEMP,NFIL,NNUM,NIP,NPROD,NSEQ`) sugere existência de um campo `NSEQ` não capturado pela extração `ALIAS->CAMPO` (pode ser referenciado apenas via SQL) — **não incluído na lista de campos por falta de confirmação via `->` no código Harbour**, mas citado aqui como observação.

---

## BLMETAS
**Propósito de negócio:** Cadastro de metas (objetivo) por indicador, sub-indicador (linha), tabela (loja) e período (ano/mês). É o valor de meta institucional usado como base para distribuição individual em `BLMETADIST`.

**Prefixo de campos:** sem prefixo fixo

**Chave de consulta / índice principal:** Ordem 1 = `CODINDIC + PadR(CODSUBIND,6) + Str(ANO,4) + Str(MES,2) + TABELA` (confirmado em `ganlib3.prg`, `gan_abce.prg`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| codindic | CHAR | Não | Código do indicador (FK para `BLCADIND.codigo`) | Ordem 1 |
| codsubind | CHAR(6) | Não | Código do sub-indicador/linha de produto (casa com `VMOBJ.jlin`) | Ordem 1 |
| ano | CHAR(4)/NUMBER(4) | Não | Ano de referência | Ordem 1 (`Str(ano,4)` / `StrZero(nAno,4)`) |
| mes | CHAR(2)/NUMBER(2) | Não | Mês de referência | Ordem 1 (`Str(mes,2)`) |
| tabela | CHAR | Não | Tabela/loja | Ordem 1 |
| meta | NUMBER(15,2) | Sim | Valor da meta cadastrada | nome de campo (par de `BLMETADIST.meta`) |

### Relacionamentos
- `codindic` → `BLCADIND.codigo` — cadastro do indicador
- `codsubind+tabela+ano+mes` → `VMOBJ.(jlin+jtab)` — apuração realizada
- Base para `BLMETADIST` (distribuição individual por vendedor)

### Rotinas .prg relevantes
- `bl_rotinas.prg` — manutenção/consulta de metas (boletim)
- `gan_abce.prg` — apuração de indicadores usando `BLMETAS`
- `ganlib3.prg` — casamento de `BLMETAS` com `BLMETADIST` na distribuição de metas

### Observações / Inferências assumidas
- Tipos de `ano`/`mes` podem ser CHAR ou NUMBER — o código usa tanto `Str()` quanto comparação direta com `Val()`, sugerindo armazenamento como string numérica de tamanho fixo.

---

## BLMETADIST
**Propósito de negócio:** Distribuição individual da meta (`BLMETAS`) por vendedor, considerando dias trabalhados no período — usada para calcular a meta proporcional de cada vendedor dentro da meta da loja/linha.

**Prefixo de campos:** sem prefixo fixo

**Chave de consulta / índice principal:** Ordem 1 = `TIPO("L") + Str(ANO,4) + Str(MES,2) + TABELA + Left(LINHA,2)` (confirmado em `ganlib3.prg`: `DbSeek("L"+Str(nAno,4)+Str(nMes,2)+blmetas->tabela+Left(blmetas->codsubind,2))`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| tipo | CHAR(1) | Não | Tipo de distribuição (valor observado: "L") | Ordem 1 |
| ano | CHAR(4)/NUMBER(4) | Não | Ano de referência | Ordem 1 |
| mes | CHAR(2)/NUMBER(2) | Não | Mês de referência | Ordem 1 |
| tabela | CHAR | Não | Tabela/loja | Ordem 1 |
| linha | CHAR(2) [INFERÊNCIA] | Não | Linha de produto (2 primeiros caracteres do sub-indicador) | Ordem 1 (`Left(codsubind,2)`) |
| codindic | CHAR [INFERÊNCIA] | Sim | Indicador relacionado | nome de campo |
| codvend | CHAR (matrícula vendedor) | Sim | Vendedor destinatário da meta | nome de campo |
| meta | NUMBER(15,2) | Sim | Meta individual distribuída | nome de campo |
| dias_trab | NUMBER(2) [INFERÊNCIA] | Sim | Dias trabalhados no período (usado no rateio proporcional) | nome de campo |
| usuario | CHAR [INFERÊNCIA] | Sim | Usuário que gerou/alterou a distribuição | nome de campo |

### Relacionamentos
- `tipo+ano+mes+tabela+linha` → `BLMETAS.(tabela+Left(codsubind,2)+ano+mes)` — meta agregada de origem
- `codvend` → `GANSENHA`/`SCADGER` — vendedor

### Rotinas .prg relevantes
- `ganlib3.prg` — geração da distribuição individual de metas a partir de `BLMETAS`
- `bl_rotinas.prg` — manutenção do boletim de metas

### Observações / Inferências assumidas
- Não foi localizado `DbSetOrder` explícito para `BLMETADIST` fora da ordem 1 acima; demais campos inferidos apenas pelo nome.

---

## BLCADIND
**Propósito de negócio:** Cadastro dos indicadores de comissão/boletim (ex.: indicadores de venda de produto, serviço) — define atributos do indicador como tipo, formato de apresentação, limites de cálculo e se é um indicador de serviço.

**Prefixo de campos:** sem prefixo fixo

**Chave de consulta / índice principal:** Ordem 1 = `CODIGO` (confirmado em `ganlib3.prg`, `gan_abce.prg`, `bl_rotinas.prg`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| codigo | CHAR | Não | Código do indicador | Ordem 1 |
| descricao | CHAR | Sim | Descrição do indicador | nome de campo |
| tipo | CHAR [INFERÊNCIA] | Sim | Tipo do indicador | nome de campo |
| formato | CHAR [INFERÊNCIA] | Sim | Máscara/formato de exibição do valor | nome de campo |
| servico | CHAR(1)/LOGICAL [INFERÊNCIA] | Sim | Indicador é de serviço ("S"/"N") | gan_abce.prg (uso combinado com `blindsrv`) |
| distrman | CHAR(1)/LOGICAL [INFERÊNCIA] | Sim | Distribuição manual permitida | nome de campo |
| apuracao | CHAR [INFERÊNCIA] | Sim | Regra/fórmula de apuração | nome de campo |
| limmaxcalc | NUMBER [INFERÊNCIA] | Sim | Limite máximo de cálculo | nome de campo |
| limmincalc | NUMBER [INFERÊNCIA] | Sim | Limite mínimo de cálculo | nome de campo |
| tipoinfmet | CHAR [INFERÊNCIA] | Sim | Tipo de informação de meta | nome de campo |
| tipometa | CHAR [INFERÊNCIA] | Sim | Tipo de meta associada | nome de campo |

### Relacionamentos
- `codigo` → `BLMETAS.codindic` — metas do indicador
- `codigo` → `BLINDSRV.codigo` (ordem 1) — indicadores de serviço vinculados

### Rotinas .prg relevantes
- `bl_rotinas.prg` — manutenção do boletim/indicadores
- `gan_abce.prg` — apuração de indicadores de comissão (produto/serviço)
- `ganlib3.prg` — casamento com `BLINDSRV`/`BLBOLETIM` na apuração

### Observações / Inferências assumidas
- A maioria dos campos de configuração (formato, limites, tipo de meta) não teve uso aritmético/comparação localizado no código lido — tipos inferidos apenas pelo nome.

---

## AGENDASERV
**Propósito de negócio:** Agenda de serviços/entregas vinculada a um pedido (ex.: instalação, montagem, entrega "GB"), com data, turno, vendedor responsável e status do agendamento.

**Prefixo de campos:** sem prefixo fixo

**Chave de consulta / índice principal:**
- Ordem 1: `Str(empresa,1) + filial + Str(pedido,7) + tabela` (confirmado em `gan_2.prg`, `ganlib3.prg`)
- Ordem 3: `filial + tiposerv + DTOS(dtagenda)` [INFERÊNCIA de composição exata] — confirmado parcialmente (`ganlib4.prg`: `dbseek(cFilial+"GB"+dtos(dData))` seguido de laço validando `filial`/`tiposerv`/`dtagenda`)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| empresa | NUMBER(1) | Não | Empresa | Ordem 1 |
| filial | CHAR(3) | Não | Filial/loja | Ordem 1 |
| pedido | NUMBER(7) | Não | Número do pedido | Ordem 1 |
| tabela | CHAR | Não | Tabela/loja de venda | Ordem 1 |
| tiposerv | CHAR(2) | Sim | Tipo de serviço agendado (valor observado: "GB") | ganlib4.prg |
| dtagenda | DATE | Sim | Data agendada para o serviço/entrega | ganlib4.prg |
| turno | CHAR [INFERÊNCIA] | Sim | Turno do agendamento | ganlib3.prg, ganlib4.prg |
| status | CHAR(1) | Sim | Status do agendamento: "P" = pré-agendado/pendente, "E" = efetivado/entregue | ganlib3.prg, caixa_lib.prg |
| codcli | CHAR/NUMBER [INFERÊNCIA] | Sim | Cliente | nome de campo |
| codvend | CHAR (matrícula vendedor) | Sim | Vendedor | ganlib3.prg |
| usuario | CHAR | Sim | Usuário que efetivou/alterou o agendamento | ganlib3.prg |
| sr_recno | NUMBER [INFERÊNCIA] | Sim | Recno espelhado (controle técnico) | padrão observado |

### Relacionamentos
- `empresa+filial+pedido+tabela` → `FCARPED.(cemp+cfil+cped+ctab)` — pedido de venda
- Relacionado a `FRSERV` via serviço "B" (frserv->gserv=="B") na baixa do agendamento

### Rotinas .prg relevantes
- `gan_2.prg` — criação de agendamento a partir do pedido
- `ganlib3.prg` — efetivação/consulta de agendamento (status "P"→"E")
- `ganlib4.prg` — consulta de agenda por filial/tipo/data (relatório de capacidade "GB")
- `caixa.prg` / `caixa_lib.prg` — baixa do agendamento no fechamento do serviço no PDV

### Observações / Inferências assumidas
- Índice de ordem 3 inferido por comportamento de busca + validação em laço, não por comentário explícito de definição de índice.

---

## AGENDANFCP
**Propósito de negócio:** Agendamento de recebimento/doca para notas fiscais complementares de fornecedor (agendamento logístico de entrada de mercadoria).

**Prefixo de campos:** sem prefixo fixo

**Chave de consulta / índice principal:** Ordem 2 = `CNPJ + NF + DTOS(DTEMISSAO) + Str(SEQNF,2)` (confirmado em `gan_467.prg`, `ganlib2.prg`, `relst.prg`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| cnpj | CHAR(14) | Não | CNPJ do fornecedor emitente | Ordem 2 |
| nf | CHAR/NUMBER | Não | Número da nota fiscal | Ordem 2 |
| dtemissao | DATE | Não | Data de emissão da NF | Ordem 2 |
| seqnf | NUMBER(2) | Não | Sequencial da NF (para NFs com mesma chave) | Ordem 2 |
| empresa | NUMBER(1) [INFERÊNCIA] | Sim | Empresa | padrão de tabela |
| filial | CHAR(3) | Sim | Filial de recebimento | gan_467.prg (`agendanfcp->filial==cFilial`) |
| codfor | CHAR/NUMBER | Sim | Código do fornecedor (FK para `SCADGER`) | gan_467.prg, ganlib2.prg |
| doca | CHAR/NUMBER [INFERÊNCIA] | Sim | Doca de recebimento | gan_467.prg (usado para montar chave de `AGENDANF`) |
| dtagenda | DATE | Sim | Data agendada para recebimento | gan_467.prg |
| horaagenda | CHAR(HH:MM) [INFERÊNCIA] | Sim | Hora agendada | nome de campo |
| seq | NUMBER(2) [INFERÊNCIA] | Sim | Sequencial do agendamento (distinto de `seqnf`) | gan_467.prg |
| dtusragen | DATE [INFERÊNCIA] | Sim | Data em que o usuário fez o agendamento | nome de campo |
| usragenda | CHAR [INFERÊNCIA] | Sim | Usuário que fez o agendamento | nome de campo |

### Relacionamentos
- `codfor` → `SCADGER.codigo` (ordem 1) — cadastro do fornecedor
- `cnpj+nf+dtemissao+seqnf` → `DETENTLIB`/`ENTLIB.(cnpj+nf+dtemissao+seqnf)` — nota fiscal de entrada relacionada
- `doca+dtagenda+seq+filial` → `AGENDANF.(doca+dtos(dtagenda)+str(seq,2)+filial)` — tabela de agenda de doca (fora deste domínio)

### Rotinas .prg relevantes
- `gan_467.prg` — geração/consulta de agendamento de NF complementar
- `ganlib2.prg` — validação de fornecedor/NF de entrada agendada
- `relst.prg` — relatório de agendamento de entrada/status logístico

### Observações / Inferências assumidas
- `doca`, `seq`, `horaagenda`, `usragenda`, `dtusragen` inferidos majoritariamente por nome; poucos usos diretos localizados fora do contexto de montagem de chave para `AGENDANF`.

---

## TLOJTEF
**Propósito de negócio:** Registro das transações de TEF (Transferência Eletrônica de Fundos — cartão de crédito/débito) realizadas no caixa da loja: autorização, NSU, bandeira, parcelamento, dados do portador do cartão e status de baixa/contabilização. É a tabela central de conciliação de cartão de crédito do PDV.

**Prefixo de campos:** `t`

**Chave de consulta / índice principal:**
- Ordem 1: `Str(temp,1) + tfil + Str(tbco,2) + tndoc` — empresa+filial+banco/adquirente+número do documento (confirmado em `ganlib4.prg`, `acc_cancelatef.prg`, `cdgs_sap_tef_manual.prg`)
- Ordem 3: `tcli` — cliente (confirmado em `caixa_lib.prg`)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| temp | NUMBER(1) | Não | Empresa | Ordem 1 |
| tfil | CHAR(3) | Não | Filial/loja | Ordem 1 |
| tbco | NUMBER(2) | Não | Código do banco/adquirente | Ordem 1 |
| tndoc | CHAR | Não | Número do documento da transação TEF | Ordem 1 |
| tcli | CHAR/NUMBER | Sim | Cliente titular da compra | Ordem 3 |
| tcx | CHAR/NUMBER [INFERÊNCIA] | Sim | Caixa/terminal PDV | nome de campo |
| tterminal | CHAR/NUMBER | Sim | Terminal TEF (copiado de `tefsite->terminal`) | caixa_lib.prg |
| tdtdoc | DATE | Sim | Data do documento/transação | acc_cancelatef.prg |
| tdtcx | DATE [INFERÊNCIA] | Sim | Data do caixa (fechamento) | nome de campo |
| tdtbx | DATE | Sim | Data de baixa da transação | ganlib4.prg |
| tbaix | LOGICAL [INFERÊNCIA] | Sim | Indicador de transação baixada | ganlib4.prg (par de `TDTBX`) |
| thoradoc | CHAR(HH:MM:SS) [INFERÊNCIA] | Sim | Hora do documento | nome de campo |
| tvr | NUMBER(15,2) | Sim | Valor da transação | acc_cancelatef.prg (`tlojtef->tvr >= _nVrCampBradesco`) |
| tvraplic | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor aplicado (parcial/estornado) | nome de campo |
| tqtparc | NUMBER(2) [INFERÊNCIA] | Sim | Quantidade de parcelas | comentário em código (`Desmembramento Lancamento NSU` associado a parcelas) |
| tnsu | NUMBER | Sim | NSU (Número Sequencial Único) da transação | ganlib4.prg |
| tautoriza | CHAR/NUMBER | Sim | Número de autorização da transação | ganlib4.prg, caixa_lib.prg |
| tautoroper | CHAR [INFERÊNCIA] | Sim | Autorização do operador (supervisor) | nome de campo |
| tadquirent | CHAR [INFERÊNCIA] | Sim | Adquirente (Cielo, Rede, etc.) | ganlib4.prg |
| tcod_crede | CHAR [INFERÊNCIA] | Sim | Código do credenciamento/estabelecimento | nome de campo |
| tnumeroec | CHAR/NUMBER [INFERÊNCIA] | Sim | Número do estabelecimento comercial (EC) | nome de campo |
| tcodigo | CHAR/NUMBER [INFERÊNCIA] | Sim | Código do meio de pagamento/bandeira | nome de campo |
| tband_nfce | CHAR [INFERÊNCIA] | Sim | Bandeira do cartão para fins de NFC-e | ganlib4.prg |
| tembosso | CHAR/DATE [INFERÊNCIA] | Sim | Data de validade do cartão (embossado) | ganlib4.prg |
| tnrocart | CHAR | Sim | Número do cartão (mascarado) | caixa_lib.prg (`substr(tlojtef->tnrocart,1,6)` — BIN do cartão) |
| tnomedono | CHAR | Sim | Nome do portador do cartão | ganlib4.prg |
| bincart | CHAR(6) [INFERÊNCIA] | Sim | BIN (6 primeiros dígitos) do cartão | nome de campo (par de `tnrocart`) |
| tprimc | LOGICAL | Sim | Indicador de "1ª compra"/primeira via | ganlib4.prg |
| tpres_lc | CHAR/LOGICAL [INFERÊNCIA] | Sim | Indicador "presente lançamento crédito" | nome de campo |
| ttabvenda | CHAR | Sim | Tabela/loja de venda | ganlib4.prg |
| tcancel | LOGICAL | Sim | Indicador de cancelamento da transação | acc_cancelatef.prg, api-billing-invoice.prg |
| torigem | CHAR | Sim | Origem da transação (ex.: copiado de `tefsite->origem`) | caixa_lib.prg, ganlib4.prg |
| tobs | CHAR | Sim | Observação | ganlib4.prg |
| tenc_cp | NUMBER(15,2) [INFERÊNCIA] | Sim | Encargo de compra | nome de campo |
| tenc_nf | NUMBER(15,2) [INFERÊNCIA] | Sim | Encargo da nota fiscal | ganlib4.prg |
| tfilctb | CHAR(3) [INFERÊNCIA] | Sim | Filial contábil | nome de campo |
| tflagctb | CHAR/NUMBER [INFERÊNCIA] | Sim | Flag de contabilização | nome de campo |
| tdtexped | DATE | Sim | Data de expedição | ganlib4.prg |
| tid | CHAR/NUMBER [INFERÊNCIA] | Sim | Identificador da transação | nome de campo |
| tnfaplic | NUMBER [INFERÊNCIA] | Sim | NF de aplicação | nome de campo |
| tuser | CHAR | Sim | Usuário que registrou a transação | nome de campo |
| tusertef | CHAR | Sim | Usuário/operador TEF | ganlib4.prg |
| methodid | CHAR/NUMBER [INFERÊNCIA] | Sim | Identificador do método de pagamento (integração TEF moderna) | nome de campo |

### Relacionamentos
- `temp+tfil+tbco+tndoc` — chave própria da transação de cartão
- `tcli` → `FRSAID.Scli` — cliente da nota de saída
- `torigem/tterminal/tautoriza/tnsu` ← `TEFSITE.(origem/terminal/autoriza/nsu)` — quando a transação é originada de pedido de e-commerce (site)
- `tchaveserv` (em `TLOJTRCX`) → `FRSERV` — vínculo com serviço agendado
- Espelhada estruturalmente em `TTEFACU` (ver abaixo)

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — gravação da transação TEF no fechamento do cupom/pedido
- `acc_cancelatef.prg` — cancelamento/disponibilização de cartão travado
- `api-billing-invoice.prg` / `api-billing-srv.prg` — atualização de `TLOJTEF` com dados da NF emitida (billing)
- `ganlib4.prg` — consolidação/migração de registros TEF (inclusive para `TTEFACU`)
- `cdgs_sap_tef_manual.prg` — ajuste manual de lançamento de TEF para integração SAP

### Observações / Inferências assumidas
- Muitos campos de controle de bandeira/adquirente/autorização não tiveram uso aritmético direto localizado — tipos assumidos como CHAR por padrão de dado textual de integração com adquirentes de cartão.
- `IsTableOracle("tlojtef")` confirma migração para Oracle.

---

## TLOJTRCX
**Propósito de negócio:** Lançamento das formas de recebimento/pagamento no fechamento do caixa/pedido (dinheiro, crédito em loja, crédito site, cartão) — um registro por forma de pagamento aplicada a um pedido, com valor, banco/agência e indicador de lançamento. Nome sugere "TEF Loja Transferência/Recebimento de CaiXa".

**Prefixo de campos:** `t`

**Chave de consulta / índice principal:** Ordem 1 = `PadR(TCOD,25)` — código/chave da transação com 25 caracteres (confirmado em `ganlib4.prg`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| tcod | CHAR(25) | Não | Código/chave único da transação de caixa | Ordem 1 |
| ttip | NUMBER(2) | Sim | Tipo de forma de pagamento (valores observados: 9 = dinheiro/crédito em loja via devsite, 20 = crédito lista/crédito loja) | caixa_lib.prg |
| tvr | NUMBER(15,2) | Sim | Valor da forma de pagamento aplicada | caixa_lib.prg (`Abs(hRet1[5])`, `Abs(tsitecred->rval)`) |
| tvrac | NUMBER(15,2) | Sim | Valor "acumulado" (inicializado em 0 na criação) | caixa_lib.prg |
| tdoc | CHAR | Sim | Descrição/tipo do documento (ex.: "DINHEIRO", "CRED.LST") | caixa_lib.prg |
| tbp | DATE | Sim | Data do lançamento (gravado com `Date()`) | caixa_lib.prg |
| tnbco | NUMBER(3) [INFERÊNCIA] | Sim | Número do banco (0 quando não aplicável) | caixa_lib.prg |
| tbco | NUMBER(2) [INFERÊNCIA] | Sim | Código do banco (1 = padrão observado) | caixa_lib.prg |
| tagen | NUMBER [INFERÊNCIA] | Sim | Agência bancária (0 quando não aplicável) | caixa_lib.prg |
| tnfd | CHAR/NUMBER | Sim | Referência ao documento de origem (NF/pedido) | caixa_lib.prg |
| tuser | CHAR | Sim | Usuário/processo que gerou o lançamento (ex.: "DEVSITE", "TEFSITE") | caixa_lib.prg |
| tped | NUMBER(7) | Sim | Pedido relacionado | caixa_lib.prg |
| ttab | CHAR | Sim | Tabela/loja | caixa_lib.prg |
| tlanc | LOGICAL | Sim | Indicador de lançamento efetivado | caixa_lib.prg (`tlojtrcx->tlanc := .T.`) |
| tterc | CHAR(23+) | Sim | Identificação de terceiro/chave composta (empresa.filial.tabela.docnum.série+cliente) | caixa_lib.prg |
| ttrans | NUMBER(2) [INFERÊNCIA] | Sim | Tipo de transação (espelha `ttip` em geral) | caixa_lib.prg |
| ttind | NUMBER [INFERÊNCIA] | Sim | Indicador de tipo (valor observado: 1) | caixa_lib.prg |
| tind | NUMBER [INFERÊNCIA] | Sim | Indicador geral (valor observado: 1) | caixa_lib.prg |
| tserie | CHAR(2) | Sim | Série do documento associado | caixa_lib.prg |
| tplano | CHAR/NUMBER [INFERÊNCIA] | Sim | Plano de pagamento | nome de campo |
| ttp_car | CHAR [INFERÊNCIA] | Sim | Tipo de cartão | nome de campo |
| tenc_ac | NUMBER(15,2) [INFERÊNCIA] | Sim | Encargo acumulado | nome de campo |
| tenc_cp | NUMBER(15,2) [INFERÊNCIA] | Sim | Encargo de compra | nome de campo |
| tchaveserv | NUMBER(9) | Sim | Chave do serviço agendado relacionado (FK para `FRSERV`, formatada com `Str(...,9)`) | caixa_lib.prg (`frserv->(DbSetOrder(4),DbSeek(Str(tlojtrcx->tchaveserv,9)))`) |

### Relacionamentos
- `tchaveserv` → `FRSERV` (ordem 4) — serviço agendado relacionado ao pagamento
- `tped+ttab` → pedido de venda (`FCARPED`/`FCPED_AT`)
- `tterc` embute chave de `TCREC`/`TSITECRED` (crédito loja/crédito site) de origem
- Consultada por `TLOJTEF.tnsu` em `ganlib4.prg` para recuperar o NSU associado ao lançamento

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — geração das formas de pagamento no fechamento do pedido/PDV (dinheiro, crédito loja, crédito site)
- `ganlib4.prg` — consulta cruzada com `TLOJTEF`/`FRSERV` para recuperação de NSU/serviço

### Observações / Inferências assumidas
- Muitos campos de controle (`ttind`, `tind`, `ttrans`) parecem redundantes entre si (valores fixos observados sempre iguais nos trechos lidos) — sua distinção exata não foi confirmada.

---

## TLOJFAT
**Propósito de negócio:** Controle de faturamento/remessa de pedidos de "Venda Futura" — registra a emissão de notas fiscais de remessa (entrega parcelada) vinculadas a um pedido, incluindo status de atendimento (`fflag`) e, em um mesmo arquivo físico, dados complementares de contrato/montagem (prefixo `c`) e itens de detalhe (prefixo `d`). É atualizada durante o processo de expedição/entrega da mercadoria.

**Prefixo de campos:** múltiplo — `f` (cabeçalho de faturamento/remessa), `c` (contrato/agendamento de montagem), `d` (detalhe/item)

**Chave de consulta / índice principal:**
- Ordem 3: `FTAB + Str(FPED,7)` — tabela+pedido (confirmado em `caixa_lib.prg`, `cor_pedidos_sem_hex_res.prg`, `derruba_pedido.prg`)
- Ordem 5: `Str(FFLAG,1) + FFIL_PED + FTAB` (comentário explícito em `atualiza_qtdetg.prg`)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| femp | NUMBER(1) | Não | Empresa | cor_fcarp_uf.prg |
| ffil | CHAR(3) | Sim | Filial | derruba_pedido.prg |
| ffil_ped | CHAR(3) | Sim | Filial do pedido de origem | atualiza_qtdetg.prg, derruba_pedido.prg |
| fped | NUMBER(7) | Não | Número do pedido | Ordem 3 |
| ftab | CHAR | Não | Tabela/loja | Ordem 3, Ordem 5 |
| fserie | CHAR(2) | Sim | Série da NF de remessa | derruba_pedido.prg |
| fndoc | CHAR/NUMBER [INFERÊNCIA] | Sim | Número do documento | nome de campo |
| flnf | NUMBER(9) | Sim | Número da NF de entrada relacionada (usado com 9 dígitos) | derruba_pedido.prg |
| fnfvf | CHAR/NUMBER(6) | Sim | Número da NF de venda futura (remessa) | derruba_pedido.prg |
| fflag | NUMBER(1) | Sim | Status da remessa: 1 = NF de Venda Futura emitida, 3 = totalmente entregue/atendido, 9 = emissão de NF de remessa interrompida | caixa.prg, cor_item_uf.prg, cor_pedidos_sem_hex_res.prg, ganlib1.prg |
| femit | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor já emitido/entregue (comparado com `fvr` para saber se pedido foi atendido) | caixa.prg (`femit >= fvr`) |
| fvr | NUMBER(15,2) | Sim | Valor total do pedido/remessa | caixa.prg |
| fnbco | CHAR/NUMBER [INFERÊNCIA] | Sim | Número do banco/agência (contexto de pagamento) | nome de campo |
| fbco | CHAR/NUMBER [INFERÊNCIA] | Sim | Código do banco | nome de campo |
| fcx | CHAR/NUMBER [INFERÊNCIA] | Sim | Caixa | nome de campo |
| fcxdt | DATE [INFERÊNCIA] | Sim | Data do caixa | nome de campo |
| fagen | CHAR/NUMBER [INFERÊNCIA] | Sim | Agência | nome de campo |
| fdep | CHAR/NUMBER [INFERÊNCIA] | Sim | Depósito de origem | nome de campo |
| fdepbco | CHAR/NUMBER [INFERÊNCIA] | Sim | Depósito bancário | nome de campo |
| filqg | CHAR(3) [INFERÊNCIA] | Sim | Filial "QG"/centralizadora | nome de campo |
| freldep | CHAR [INFERÊNCIA] | Sim | Relação/depósito de referência | nome de campo |
| ftrans | CHAR [INFERÊNCIA] | Sim | Transportadora | nome de campo |
| fccli | CHAR/NUMBER [INFERÊNCIA] | Sim | Código do cliente (complementar a `fncli`) | nome de campo |
| fncli | CHAR [INFERÊNCIA] | Sim | Nome do cliente | nome de campo |
| recped | NUMBER [INFERÊNCIA] | Sim | Recno do pedido de origem | nome de campo |
| sr_recno | NUMBER [INFERÊNCIA] | Sim | Recno espelhado (controle técnico) | padrão observado |
| ccontrat | CHAR/NUMBER [INFERÊNCIA] | Sim | Número do contrato (montagem/assinatura) | nome de campo (prefixo `c`) |
| cdtassem | DATE [INFERÊNCIA] | Sim | Data de montagem/assembly agendada | nome de campo (prefixo `c`) |
| cfil | CHAR(3) [INFERÊNCIA] | Sim | Filial (registro tipo "c") | nome de campo |
| cpdt | CHAR/NUMBER [INFERÊNCIA] | Sim | Pedido (registro tipo "c") | nome de campo |
| dcod | CHAR (código de produto) | Sim | Código do produto (registro tipo "d" — item de detalhe) | cor_item_uf.prg (`FCARP_CP->dcod`, campo análogo) |
| dqte | NUMBER [INFERÊNCIA] | Sim | Quantidade (registro tipo "d") | nome de campo |
| dunit | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor unitário (registro tipo "d") | nome de campo |

### Relacionamentos
- `ftab+fped` → `FCARPED.(ctab+cped)` — pedido de origem (venda futura)
- `femp+ffil_ped+flnf+fserie` → `ERENT`/`AERENT` (ordem 5) — nota fiscal de entrada de remessa
- `femp+ffil+fnfvf` → `FRSAID.(semp+sfil+snumdoc+sserie)` — NF de remessa emitida
- Relacionado a `TLOJVF`/`TLOJVFCP` no fluxo de venda futura (mesmo domínio de negócio)

### Rotinas .prg relevantes
- `caixa.prg` / `caixa_old.prg` — validação de pedido já atendido/remessa interrompida no PDV
- `derruba_pedido.prg` — cancelamento/estorno de pedido com remessas pendentes
- `cor_item_uf.prg` / `cor_pedidos_sem_hex_res.prg` — correção de itens/pedidos sem baixa de estoque (hex_res)
- `atualiza_qtdetg.prg` — atualização de quantidade entregue por filial/tabela (ordem 5)
- `emite_rem_ant.prg` — emissão de remessa antecipada
- `estoqmin.prg` — consulta de estoque mínimo considerando remessas pendentes
- `cor_fcarp_uf.prg` — correção de flag de cross-docking

### Observações / Inferências assumidas
- A coexistência de prefixos `f`/`c`/`d` no mesmo alias sugere que a tabela física `TLOJFAT` foi originalmente concebida (ou posteriormente ampliada) para armazenar múltiplos "tipos" de registro em um único arquivo — padrão comum em Clipper/DBF para evitar criação de novos arquivos. Não foi possível confirmar um campo discriminador de tipo de registro além do uso implícito de `fflag` e do próprio prefixo do campo.

---

## TLOJVF
**Propósito de negócio:** Cabeçalho de controle de "Venda Futura" (pedido cuja NF de venda é emitida antecipadamente e a mercadoria é entregue depois, por uma ou mais remessas). Guarda a NF de venda futura (VF), o pedido, cancelamento e dados de remessa.

**Prefixo de campos:** `v`

**Chave de consulta / índice principal:** Ordem 1 = `Str(vemp,1) + vfil + Str(vped,7) + vtab` (confirmado em `bi_exporta_servicos.prg`: casa com `FRSERV.(gemp+gfil+gped+gtabvnd)`; e em `corretor_nfe.prg` com `frsaid->(semp+sfil+sped+stab)`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| vemp | NUMBER(1) | Não | Empresa | Ordem 1 |
| vfil | CHAR(3) | Não | Filial | Ordem 1 |
| vped | NUMBER(7) | Não | Pedido | Ordem 1 |
| vtab | CHAR | Não | Tabela/loja | Ordem 1 |
| vfil_est | CHAR(3) [INFERÊNCIA] | Sim | Filial de estoque (alternativa à filial de venda, usada quando a remessa sai de outra filial) | acc_extrai_pedvf.prg (`Str(VEMP,1)+cFilEst+Str(VNFVF,6)+VSERIE`) |
| vnfvf | NUMBER(6) | Sim | Número da NF de venda futura | acc_extrai_pedvf.prg, bi_exporta_servicos.prg |
| vserie | CHAR(2) | Sim | Série da NF de venda futura | acc_extrai_pedvf.prg |
| vdtnf | DATE [INFERÊNCIA] | Sim | Data de emissão da NF | nome de campo |
| vcli | CHAR/NUMBER [INFERÊNCIA] | Sim | Cliente | nome de campo |
| vcanc | LOGICAL [INFERÊNCIA] | Sim | Indicador de cancelamento | nome de campo |
| vflag | CHAR/NUMBER [INFERÊNCIA] | Sim | Flag de status (análogo a `TLOJFAT.fflag`) | nome de campo |
| vrem | NUMBER [INFERÊNCIA] | Sim | Número/quantidade de remessas | nome de campo |
| vvrnf | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor da NF | nome de campo |
| vvr_emit | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor já emitido em remessas | nome de campo |
| vtx_uf | NUMBER(8,2) [INFERÊNCIA] | Sim | Alíquota/taxa de UF (DIFAL) | nome de campo |
| vuf_emit | CHAR(2) [INFERÊNCIA] | Sim | UF de emissão | nome de campo |

### Relacionamentos
- `vemp+vfil+vped+vtab` → `FRSERV.(gemp+gfil+gped+gtabvnd)` — serviço relacionado ao pedido de venda futura
- `vemp+vfil+vnfvf+vserie` → `FRSAID.(semp+sfil+snumdoc+sserie)` e `AFRSAID` (histórico) — nota fiscal de saída da venda futura
- Relacionado a `TLOJVFCP` (complemento/itens) e `TLOJFAT` (remessas) no mesmo fluxo de negócio

### Rotinas .prg relevantes
- `acc_extrai_pedvf.prg` — extração/conciliação de pedidos de venda futura com `FRSAID`/`AFRSAID`/`FRSDV`
- `bi_exporta_servicos.prg` — exportação de serviços vinculados a venda futura para BI
- `caixa_lib.prg` / `caixa_lib_old.prg` — consulta de venda futura na baixa de serviço no PDV
- `corretor_nfe.prg` — correção de vínculo NF×pedido de venda futura

### Observações / Inferências assumidas
- Campo `vflag` inferido por analogia com `TLOJFAT.fflag` (mesmo domínio de negócio); não há confirmação direta de uso no código lido.

---

## TLOJVFCP
**Propósito de negócio:** Complemento/detalhe de "Venda Futura" — relaciona a NF de venda futura (`fnfvf`) com a(s) NF(s) de remessa (`fnfrem`) e a NF real de saída (`FRSAID`), permitindo rastrear cada remessa parcial de um pedido de venda futura.

**Prefixo de campos:** `f`

**Chave de consulta / índice principal:** Ordem 1 = `Str(femp,1) + ffil + Str(fnfvf,6) + fserie` (confirmado em `ganlib3.prg`: usado para buscar `FRSAID` a partir de `TLOJVFCP`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| femp | NUMBER(1) | Não | Empresa | Ordem 1 |
| ffil | CHAR(3) | Não | Filial | Ordem 1 |
| fnfvf | NUMBER(6) | Não | Número da NF de venda futura | Ordem 1 |
| fserie | CHAR(2) | Não | Série da NF de venda futura | Ordem 1 |
| fped | NUMBER(7) [INFERÊNCIA] | Sim | Pedido | consultasinistros.prg (busca por `semp+sfil+cPed`) |
| ftab | CHAR [INFERÊNCIA] | Sim | Tabela/loja | extrai_garantias.prg (`"1"+cFilial+str(gped,7)+gtab`) |
| fcod | CHAR (código de produto) [INFERÊNCIA] | Sim | Código do produto | nome de campo |
| fqte | NUMBER [INFERÊNCIA] | Sim | Quantidade | nome de campo |
| funit | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor unitário | nome de campo |
| fnfrem | CHAR/NUMBER [INFERÊNCIA] | Sim | Número da NF de remessa | nome de campo |
| fnfrserie | CHAR(2) [INFERÊNCIA] | Sim | Série da NF de remessa | nome de campo |
| fnfrdt | DATE [INFERÊNCIA] | Sim | Data da NF de remessa | nome de campo |
| fnfr4 | CHAR/NUMBER [INFERÊNCIA] | Sim | Número da NF de remessa (variante/4ª via?) | nome de campo |
| fnfr4serie | CHAR(2) [INFERÊNCIA] | Sim | Série da NF de remessa (variante) | nome de campo |
| fufesp | CHAR(2) [INFERÊNCIA] | Sim | UF especial (regra fiscal de destino) | nome de campo |
| sercon | CHAR [INFERÊNCIA] | Sim | Série de conferência/controle | ganlib4.prg (comentário "conferir sercon" ao ler `atLojTef`, campo análogo em outra tabela do mesmo grupo) |

### Relacionamentos
- `femp+ffil+fnfvf+fserie` → `FRSAID.(semp+sfil+snumdoc+sserie)` — NF real de saída
- `fped+ftab` → `FRSAID.(sped+stab)` / `FRSERV.(gped+gtab)` — pedido/serviço de origem
- Relacionado a `TLOJVF` (cabeçalho da venda futura) e a sinistros/garantias (`consultasinistros.prg`, `extrai_garantias.prg`)

### Rotinas .prg relevantes
- `ganlib3.prg` — casamento de `TLOJVFCP` com `FRSAID` para determinar NF real de remessa
- `consultasinistros.prg` — consulta de sinistro vinculado a pedido de venda futura
- `extrai_garantias.prg` — extração de garantias vinculadas a itens de venda futura
- `fincentivo.prg` — apuração de incentivo financeiro sobre pedidos de venda futura
- `gan_2.prg` / `ganlib2.prg` — consulta de complemento de venda futura no fluxo de pedido

### Observações / Inferências assumidas
- Muitos campos de NF de remessa (`fnfr4`, `fnfr4serie`) sugerem suporte a múltiplas remessas por pedido, mas a regra exata de uso de `fnfrem` vs. `fnfr4` não foi confirmada no código lido.

---

## TEFSITE
**Propósito de negócio:** Registro das transações de pagamento (TEF, PIX, giftcard, boleto etc.) originadas de pedidos do site/e-commerce (Fast Shop online), que são conciliadas com o pedido físico no PDV da loja no momento da entrega/instalação. Faz a ponte entre o pedido do site (`pedsite`) e o pedido interno da loja (`empresa+filpedido+pedido+tabela`).

**Prefixo de campos:** sem prefixo fixo

**Chave de consulta / índice principal:** Ordem 1 = `PEDSITE` (confirmado em `caixa_lib.prg`: `DbSeek(PadR(AllTrim(SubStr(tcrec->RINSTR,10)),Len(tefsite->PEDSITE)))`). Buscas adicionais (não necessariamente indexadas) por `Str(empresa,1)+filpedido+Str(pedido,7)+tabela[+"00"+pedsite]`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| pedsite | CHAR | Não | Identificador do pedido no site/e-commerce | Ordem 1 |
| empresa | NUMBER(1) | Sim | Empresa | caixa_lib.prg |
| filpedido | CHAR(3) | Sim | Filial do pedido | caixa_lib.prg |
| pedido | NUMBER(7) | Sim | Número do pedido interno (loja) | caixa_lib.prg |
| tabela | CHAR | Sim | Tabela/loja | caixa_lib.prg |
| filnf | CHAR(3) [INFERÊNCIA] | Sim | Filial da NF | caixa_lib.prg (`tefsite->status:="C"`, `tefsite->filnf:=RetBolBrad->filnf`) |
| nf | CHAR/NUMBER [INFERÊNCIA] | Sim | Número da NF | nome de campo |
| serie | CHAR(2) [INFERÊNCIA] | Sim | Série da NF | nome de campo |
| status | CHAR(1) | Sim | Status do registro (valores observados: "C" = concluído/confirmado, "P" = pendente) | caixa_lib.prg |
| meiopgto | CHAR(4) | Sim | Código do meio de pagamento (ex.: "5108", "5113", "5117", "5120", "5121" — PIX, boleto, TLV, etc.) | caixa_lib.prg |
| pixid | CHAR [INFERÊNCIA] | Sim | Identificador da transação PIX | caixa_lib.prg (`eh_Cond_PIX_Site(meiopgto) .AND. EMPTY(pixid)`) |
| nsu | NUMBER | Sim | NSU da transação de cartão | caixa_lib.prg |
| banco | NUMBER(2) [INFERÊNCIA] | Sim | Código do banco emissor do cartão | caixa_lib.prg (`Str(tefsite->banco,2)`) |
| autoriza | CHAR/NUMBER [INFERÊNCIA] | Sim | Número de autorização | caixa_lib.prg |
| bincart | CHAR(6) [INFERÊNCIA] | Sim | BIN do cartão | nome de campo (par de `TLOJTEF.bincart`) |
| nrautoriza | CHAR/NUMBER [INFERÊNCIA] | Sim | Número de autorização (variante) | nome de campo |
| terminal | CHAR/NUMBER | Sim | Terminal TEF de origem | caixa_lib.prg (copiado para `TLOJTEF.tterminal`) |
| numeroec | CHAR/NUMBER [INFERÊNCIA] | Sim | Número do estabelecimento comercial | nome de campo |
| contrato | CHAR/NUMBER [INFERÊNCIA] | Sim | Contrato associado (financiamento?) | nome de campo |
| parcela | NUMBER(2) [INFERÊNCIA] | Sim | Número de parcelas | nome de campo |
| origem | CHAR | Sim | Origem da transação (copiada para `TLOJTEF.torigem`) | caixa_lib.prg |
| vlrtotal | NUMBER(15,2) | Sim | Valor total da transação | caixa_lib.prg |
| vlrenc_cp | NUMBER(15,2) [INFERÊNCIA] | Sim | Valor de encargo de compra | nome de campo |
| dtatrans | DATE | Sim | Data da transação | caixa_lib.prg |
| horatrans | CHAR(HH:MM:SS) [INFERÊNCIA] | Sim | Hora da transação | nome de campo |
| dtentrega | DATE [INFERÊNCIA] | Sim | Data prevista de entrega | nome de campo |
| dtaprocini | DATE [INFERÊNCIA] | Sim | Data de início de processamento | nome de campo |
| dtaprocupd | DATE [INFERÊNCIA] | Sim | Data da última atualização de processamento | nome de campo |
| tipoentrega | CHAR [INFERÊNCIA] | Sim | Tipo de entrega (retirada/entrega) | nome de campo |
| filareproc | CHAR [INFERÊNCIA] | Sim | Fila de reprocessamento | nome de campo |
| priorizado | LOGICAL [INFERÊNCIA] | Sim | Indicador de priorização de processamento | nome de campo |
| giftcard | CHAR/LOGICAL [INFERÊNCIA] | Sim | Indicador/código de giftcard usado como pagamento | nome de campo |
| redempcode | CHAR [INFERÊNCIA] | Sim | Código de resgate (giftcard/promoção) | nome de campo |
| fastinc | LOGICAL | Sim | Indicador de pedido "Fast Incentivo" (desconsiderado em certas rotinas de conciliação) | caixa_lib.prg |
| pid | NUMBER [INFERÊNCIA] | Sim | Identificador de processo (zerado ao reprocessar) | caixa_lib.prg (`TEFSITE->PID := 0`) |
| tid | CHAR/NUMBER [INFERÊNCIA] | Sim | Identificador da transação (integração) | nome de campo |
| arquivo | CHAR [INFERÊNCIA] | Sim | Nome do arquivo de origem (importação em lote) | nome de campo |
| documento | CHAR/NUMBER [INFERÊNCIA] | Sim | Número de documento | nome de campo |
| cliente | CHAR/NUMBER [INFERÊNCIA] | Sim | Cliente | nome de campo |
| cnpj | CHAR(14) [INFERÊNCIA] | Sim | CNPJ (quando aplicável, nota de terceiro) | nome de campo |
| codtransp | CHAR/NUMBER [INFERÊNCIA] | Sim | Código de transportadora | nome de campo |
| num_linha | NUMBER [INFERÊNCIA] | Sim | Número da linha (arquivo de importação) | nome de campo |
| periodo | CHAR [INFERÊNCIA] | Sim | Período de referência | nome de campo |
| pedvtex | CHAR [INFERÊNCIA] | Sim | Identificador do pedido na plataforma VTEX | nome de campo |
| obs | CHAR | Sim | Observação | caixa_lib.prg |
| methodid | CHAR/NUMBER [INFERÊNCIA] | Sim | Identificador do método de pagamento | nome de campo (par de `TLOJTEF.methodid`) |
| codigo | CHAR/NUMBER [INFERÊNCIA] | Sim | Código do registro | nome de campo |

### Relacionamentos
- `pedsite` → `TSITECRED.rpedsite` (ordem 3) — crédito/estorno relacionado ao pedido do site
- `empresa+filpedido+pedido+tabela` → `FCARPED`/`FCPED_AT`/`HEX_RES` — pedido físico da loja
- Alimenta `TLOJTEF` (origem, terminal, autoriza, nsu) quando a compra veio do site
- Alimenta `TLOJTRCX` (forma de pagamento "TEFSITE"/crédito lista) na baixa do pedido

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — motor principal de conciliação de pedido site × loja (validação de meio de pagamento, PIX, TEF, giftcard, geração de `TLOJTEF`/`TLOJTRCX`)

### Observações / Inferências assumidas
- Tabela com grande quantidade de campos de integração (VTEX, PIX, giftcard) cuja semântica exata depende de regras de negócio não documentadas (`eh_Cond_PIX_Site`, `Cond_PIX_Site`, `CodSiteCpgt_leJour` — funções auxiliares não expandidas neste levantamento).
- `IsTableOracle("tefsite")` confirma migração para Oracle.

---

## TTEFACU
**Propósito de negócio:** Tabela "acumuladora"/espelho histórico de `TLOJTEF`, com estrutura de campos idêntica. Usada para consolidar/armazenar transações de TEF já processadas (possivelmente após o fechamento do dia ou da baixa), evitando que a tabela operacional `TLOJTEF` cresça indefinidamente e permitindo consultas históricas via os aliases auxiliares `aTLojTef`/`atTefAcu` observados no código.

**Prefixo de campos:** `t` (idêntico a `TLOJTEF`)

**Chave de consulta / índice principal:** Estrutura e ordens equivalentes às de `TLOJTEF` (ordem 1 = `temp+tfil+tbco(2)+tndoc`), conforme uso conjunto em `ganlib4.prg` (`tLojTef->(dbsetorder(1),dbseek(...))` e o correspondente `atLojTef`/`tTefAcu`/`atTefAcu`).

### Campos
Idênticos aos de `TLOJTEF` (ver seção acima): `bincart`, `methodid`, `tadquirent`, `tautoriza`, `tautoroper`, `tbaix`, `tband_nfce`, `tbco`, `tcancel`, `tcli`, `tcod_crede`, `tcodigo`, `tcx`, `tdtbx`, `tdtcx`, `tdtdoc`, `tdtexped`, `tembosso`, `temp`, `tenc_cp`, `tenc_nf`, `tfil`, `tfilctb`, `tflagctb`, `thoradoc`, `tid`, `tndoc`, `tnfaplic`, `tnomedono`, `tnrocart`, `tnsu`, `tnumeroec`, `tobs`, `torigem`, `tpres_lc`, `tprimc`, `tqtparc`, `ttabvenda`, `tterminal`, `tuser`, `tusertef`, `tvr`, `tvraplic`.

### Relacionamentos
- Mesmos relacionamentos de `TLOJTEF` (ver acima) — funciona como sua contraparte de acumulação/histórico
- Consultada em conjunto com `TLOJTEF` nas mesmas rotinas de recuperação de NSU/dados de transação (`ganlib4.prg`)

### Rotinas .prg relevantes
- `ganlib4.prg` — leitura conjunta `tLojTef`/`tTefAcu` (e variantes Oracle `atLojTef`/`atTefAcu`) para recuperação de NSU e dados de transação já consolidados

### Observações / Inferências assumidas
- **[INFERÊNCIA FORTE]** O propósito exato de "acumulador" é inferido pelo nome da tabela (TEF + ACU = acumulado) e pelo padrão de uso em paralelo com `TLOJTEF` em `ganlib4.prg`, sempre como fonte alternativa de leitura (não houve `DbAppend`/`Replace` direto em `TTEFACU` nos trechos lidos — apenas leitura). Não foi possível confirmar a regra exata de quando um registro migra de `TLOJTEF` para `TTEFACU`.
- `IsTableOracle("ttefacu")` confirma migração para Oracle.

---

## TSITECRED
**Propósito de negócio:** Controle de crédito/estorno gerado a partir de pedidos do site (e-commerce) — usado quando um pagamento do site precisa ser convertido em crédito para uso na loja (ex.: cancelamento parcial, troca, crédito de lista de casamento) ou conciliado com `TCREC` (título de recebimento da loja).

**Prefixo de campos:** `r`

**Chave de consulta / índice principal:**
- Ordem 1: `Str(remp,1) + rfil + Str(rdocnum,6) + rserie` (confirmado em `ganlib3.prg`)
- Ordem 3: `rpedsite` (confirmado em `caixa_lib.prg`)
- Ordem 5: `Str(rcodlst,6)` [INFERÊNCIA de tamanho] (confirmado em `export2site.prg`)

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| remp | NUMBER(1) | Não | Empresa | Ordem 1 |
| rfil | CHAR(3) | Não | Filial | Ordem 1 |
| rdocnum | NUMBER(6) | Não | Número do documento | Ordem 1 |
| rserie | CHAR(2) | Não | Série do documento | Ordem 1 |
| rpedsite | CHAR | Sim | Pedido do site (FK para `TEFSITE.pedsite`) | Ordem 3 |
| rcodlst | NUMBER(6) [INFERÊNCIA] | Sim | Código de lista (ex.: lista de casamento — `rnoiva`/`rnoivo`) | Ordem 5, export2site.prg |
| rval | NUMBER(15,2) | Sim | Valor do crédito/estorno | caixa_lib.prg (`Abs(tsitecred->rval)`) |
| rtab | CHAR | Sim | Tabela/loja | caixa_lib.prg (`tsitecred->rtab`) |
| rstatus1 | CHAR [INFERÊNCIA] | Sim | Status primário do registro | nome de campo |
| rstatus2 | CHAR [INFERÊNCIA] | Sim | Status secundário do registro | nome de campo |
| rcredstat | CHAR [INFERÊNCIA] | Sim | Status do crédito | nome de campo |
| rtipcred | CHAR [INFERÊNCIA] | Sim | Tipo de crédito | nome de campo |
| rdocori | CHAR/NUMBER [INFERÊNCIA] | Sim | Documento de origem | nome de campo |
| rdoctip | CHAR [INFERÊNCIA] | Sim | Tipo de documento | nome de campo |
| rdoctipori | CHAR [INFERÊNCIA] | Sim | Tipo de documento de origem | nome de campo |
| rfil_ori | CHAR(3) [INFERÊNCIA] | Sim | Filial de origem | nome de campo |
| rserieori | CHAR(2) [INFERÊNCIA] | Sim | Série de origem | nome de campo |
| renvsite | LOGICAL [INFERÊNCIA] | Sim | Indicador de envio ao site (integração) | nome de campo |
| rnoiva | CHAR [INFERÊNCIA] | Sim | Nome da "noiva" (contexto de lista de casamento — ver `tlojtrcx->tterc` que concatena `rnoiva`) | caixa_lib.prg |
| rnoivo | CHAR [INFERÊNCIA] | Sim | Nome do "noivo" (idem) | nome de campo |
| rseqgeral | NUMBER [INFERÊNCIA] | Sim | Sequencial geral do registro | nome de campo |

### Relacionamentos
- `remp+rfil+rdocnum+rserie` → `TCREC.(remp+rfil+rdocnum+rserie)` — título de recebimento da loja
- `rpedsite` → `TEFSITE.pedsite` — pedido do site de origem
- Alimenta `TLOJTRCX` (forma de pagamento "CRED.LST") na baixa de crédito de lista/site no caixa

### Rotinas .prg relevantes
- `caixa_lib.prg` / `caixa_lib_old.prg` — geração de lançamento de crédito de lista/site no fechamento do caixa
- `export2site.prg` — exportação de lista de crédito (`rcodlst`) para o site
- `ganlib3.prg` — conciliação `TSITECRED` × `TCREC`

### Observações / Inferências assumidas
- Campos `rnoiva`/`rnoivo` sugerem uso específico para o programa de "Lista de Casamento" da Fast Shop (crédito de presentes convertido em valor para o casal usar na loja) — inferência baseada no nome e no contexto de concatenação em `TLOJTRCX->tterc`.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    VMBASE ||--o{ VMOBJ : "alimenta (bvrnf/bmb2 -> jreal/jrealmg)"
    VMOBJ }o--|| BLMETAS : "codindic+codsubind+ano+mes+tabela"
    BLMETAS ||--o{ BLMETADIST : "distribui meta por vendedor"
    BLCADIND ||--o{ BLMETAS : "codigo -> codindic"
    VMBASE }o--|| FMP : "bcod+btab (campanha de pontos)"
    VMBASE }o--|| FFL_COMIS : "transferencia de comissao (de/para)"
    VMBASE }o--o{ EXTRVEND : "evend+etipo+edtnf (extrato do vendedor)"

    CUPON ||--|{ CUPON_CP : "uemp+ufil+unum+uip = nemp+nfil+nnum+nip"
    CUPON }o--|| FRSAID_EXT : "uemp+ufil+unum -> semp+sfil+snumdoc"

    TLOJTEF ||--o{ TLOJTRCX : "tchaveserv -> FRSERV (via forma de pgto)"
    TEFSITE ||--o{ TLOJTEF : "origem/terminal/autoriza/nsu"
    TEFSITE ||--o{ TLOJTRCX : "pedido site -> forma de pagamento loja"
    TEFSITE ||--o{ TSITECRED : "pedsite -> rpedsite"
    TSITECRED }o--|| TCREC_EXT : "remp+rfil+rdocnum+rserie"
    TLOJTEF ||--|| TTEFACU : "mesma estrutura (operacional x acumulado)"

    TLOJVF ||--o{ TLOJVFCP : "vemp+vfil+vped+vtab (cabecalho x remessas)"
    TLOJVFCP }o--|| FRSAID_EXT : "femp+ffil+fnfvf+fserie"
    TLOJFAT }o--|| FCARPED_EXT : "ftab+fped (venda futura)"
    TLOJFAT }o--o{ TLOJVF : "mesmo dominio de venda futura"

    AGENDASERV }o--|| FCARPED_EXT : "empresa+filial+pedido+tabela"
    AGENDANFCP }o--|| SCADGER_EXT : "codfor -> fornecedor"
    AGENDANFCP }o--|| ENTLIB_EXT : "cnpj+nf+dtemissao+seqnf"

    FMPBEM ||--o{ FMPBEM_CP_EXT : "ncm+dtini (nao pertence a este dominio)"

    VMBASE {
        number bemp PK
        char bfil PK
        date bdt PK
        char btab PK
        number bnf PK
        char bserie PK
        char bcod
        number bqte
        number bvrnf
        number bmb2
        char bvend
        char blinha
    }
    VMOBJ {
        number jemp PK
        char jtip PK
        char jmesano PK
        char jtab PK
        char jlin PK
        number jobj
        number jreal
        number jating
    }
    BLMETAS {
        char codindic PK
        char codsubind PK
        char ano PK
        char mes PK
        char tabela PK
        number meta
    }
    CUPON {
        number uemp PK
        char ufil PK
        number unum PK
        char utab
        number uped
        char uvend
        char ucli
    }
    CUPON_CP {
        number nemp PK
        char nfil PK
        number nnum PK
        number nip PK
        char nprod
        number nqte
        number nvr
    }
    TLOJTEF {
        number temp PK
        char tfil PK
        number tbco PK
        char tndoc PK
        char tcli
        number tvr
        char tautoriza
        number tnsu
        boolean tcancel
    }
    TLOJTRCX {
        char tcod PK
        number ttip
        number tvr
        char tped
        char ttab
        number tchaveserv
    }
    TEFSITE {
        char pedsite PK
        number empresa
        char filpedido
        number pedido
        char tabela
        char meiopgto
        char status
    }
    TSITECRED {
        number remp PK
        char rfil PK
        number rdocnum PK
        char rserie PK
        char rpedsite
        number rval
    }
    TLOJFAT {
        number femp
        char ftab PK
        number fped PK
        number fflag
        number fnfvf
    }
    TLOJVF {
        number vemp PK
        char vfil PK
        number vped PK
        char vtab PK
        number vnfvf
        char vserie
    }
    TLOJVFCP {
        number femp PK
        char ffil PK
        number fnfvf PK
        char fserie PK
        number fped
    }
    AGENDASERV {
        number empresa PK
        char filial PK
        number pedido PK
        char tabela PK
        char status
        date dtagenda
    }
    AGENDANFCP {
        char cnpj PK
        char nf PK
        date dtemissao PK
        number seqnf PK
        char codfor
    }
```
