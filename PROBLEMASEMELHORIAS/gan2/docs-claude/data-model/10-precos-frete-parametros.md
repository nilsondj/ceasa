# Modelo de Dados — Tabelas de Preço, Frete e Parâmetros do Sistema

> Domínio: `ftabpr`, `ftabven`, `ftabcel`, `ftab_acess`, `etabfrete`, `fretes`, `sparamto`, `qloc`, `diasimprm`, `calend`, `snop`, `age_det`
>
> Reconstrução feita por engenharia reversa do código-fonte xHarbour/Harbour do sistema GAN (Fast Shop), a partir de `ALIAS->CAMPO`, `DbSetOrder`/`DbSeek`, `DbCreate`, `IsTableOracle()` e SQL embutido (`SqlParse`/`Query`). Não existe DDL centralizado — não há garantia de que a lista de campos abaixo seja 100% completa (apenas campos efetivamente referenciados no código foram capturados); marcações `[INFERÊNCIA]` indicam hipóteses não confirmadas por evidência direta.
>
> O arquivo `docs-claude/appendix/_consolidado_analises_legadas.md` foi consultado como fonte primária. Só continha conteúdo relevante para `SPARAMTO` (fechamento de estoque mensal, campos `PEMP/PFILIAL/PFECH_M/PFECH_A/PF_EST`) e menções pontuais a `SNOP` (natureza de operação) dentro de análises de estoque/NFe. As demais 10 tabelas deste domínio não tinham análise prévia consolidada e foram integralmente reconstruídas a partir do código nesta sessão.

---

## FTABPR
**Propósito de negócio:** Tabela mestre de preços de venda por tabela comercial (`BNUM`), filial (`BFILIAL`) e produto/SKU (`BCOD`/`BPROD`). É a tabela central de precificação do GAN: guarda preço de etiqueta, preços por condição de pagamento, margens, markups, impostos embutidos no preço, taxas de juros por faixa de parcelamento, campos de "memória" do custo do fornecedor/pedido de origem e flags de promoção. Tabela `96`/filial `00` é usada como "tabela padrão" em várias rotinas (`basevendas1.prg`, `confmatpr.prg`).
**Prefixo de campos:** `B`
**Chave de consulta / índice principal:** Ordem 1 = `BNUM + BFILIAL + BCOD` (confirmado em dezenas de `DbSeek(cTabela+cSubTabela+cCodProd)` e em `SELECT ... FROM FTABPR WHERE BNUM=? AND BFILIAL=? AND BCOD=?`). Existe também uso de `BNUM+BFILIAL+BPROD` como sinônimo de `BCOD` em alguns trechos (`gan_1.prg:80196`). Índice secundário observado em `cpprom.prg`: `BCOD+BNUM` (tag T00001).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| BNUM | CHAR(2) | Não | Código da tabela de preço (ex.: '96' geral, '75', '83', '65', '53' etc.) | api-pricing.prg, gan_1.prg, cpprom.prg |
| BFILIAL | CHAR(2) | Não | Filial a que se aplica o preço ('00' = todas as filiais/padrão) | api-pricing.prg:722, caixa_lib.prg:36696 |
| BCOD | CHAR(14) | Não | Código do produto/SKU (mesmo domínio de ECOD/MCOD) | api-pricing.prg, altprserv.prg:294 |
| BPROD | CHAR(14) | Sim [INFERÊNCIA] | Sinônimo/alias de BCOD usado em alguns SELECTs | gan_1.prg:80196 |
| BDESC | CHAR(?) [INFERÊNCIA] | Sim | Descrição do produto na tabela de preço | uso genérico em telas |
| BCAT | CHAR(?) [INFERÊNCIA] | Sim | Categoria do produto | — |
| BLIN | CHAR(?) [INFERÊNCIA] | Sim | Linha do produto (agrupador comercial) | gan_1.prg:14402 (`WHERE BLIN = ?`) |
| BPRECO1 | NUMBER(13,2) | Sim | Preço de venda / valor da etiqueta (principal) | api-pricing.prg:723, altprserv.prg:301 |
| BPRECO2 | NUMBER(13,2) | Sim | Preço de venda alternativo (2ª condição) | altprserv.prg:302 |
| BPRECO3 | NUMBER(13,2) | Sim | Preço de venda alternativo (3ª condição) | altprserv.prg:303 |
| BPRLIM | NUMBER(13,2) | Sim | "Ger.Lj/Reg.até" — preço/limite de gerência de loja para liberação | altprserv.prg:277,299 |
| BPRCAL | NUMBER(13,2) | Sim | "Pr.Etiq.Calc" — preço de etiqueta calculado (deve ser < BPRECO1) | altprserv.prg:278,300 |
| BPRFIX | NUMBER(13,2) [INFERÊNCIA] | Sim | Preço fixo (sem cálculo de margem) | nome do campo |
| BPRANT | NUMBER(13,2) [INFERÊNCIA] | Sim | Preço anterior (histórico da última alteração) | nome do campo |
| BPRPROM | NUMBER(13,2) | Sim | Preço promocional | encargos.prg, TemPromocao() |
| BFIX_AV | NUMBER(13,2) | Sim | Valor fixo à vista | altprserv.prg:276,298 |
| BFIX_PARC | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor fixo parcelado | nome do campo, análogo a BFIX_AV |
| BCPG | CHAR(2) | Sim | Condição de pagamento associada ao preço (FK → TCPG_VEN.VCOD) | api-pricing.prg:724, altprserv.prg:304 |
| BOC_CPG | CHAR(2) [INFERÊNCIA] | Sim | Condição de pagamento "oculta"/alternativa | nome análogo a BCPG |
| BOC_JRS | NUMBER [INFERÊNCIA] | Sim | Taxa de juros "oculta"/alternativa | nome análogo a BJUR |
| BJUR | NUMBER(6,2) | Sim | Taxa de juros padrão do parcelamento | ganlib2 (uso genérico) |
| BJUR_P1 | NUMBER(6,2) | Sim | Taxa de juros — faixa/parcela 1 | altprserv.prg:308, gan_23f.prg:1509 |
| BJUR_P2 | NUMBER(6,2) | Sim | Taxa de juros — faixa/parcela 2 | altprserv.prg |
| BJUR_Q1 | NUMBER(3) | Sim | Quantidade de parcelas associada a BJUR_P1 | altprserv.prg:307 |
| BJUR_Q2 | NUMBER(3) | Sim | Quantidade de parcelas associada a BJUR_P2 | altprserv.prg:309 |
| BPROM_CPG | CHAR(2) | Sim | Condição de pagamento da oferta/promoção | api-pricing.prg:239 |
| BPROM_JRS | NUMBER(6,2) | Sim | Taxa de juros da oferta/promoção | api-pricing.prg:239 |
| BSUG | NUMBER(13,2) [INFERÊNCIA] | Sim | Preço sugerido | cpmail3.prg:139 |
| BSUG_CPG | CHAR(2) [INFERÊNCIA] | Sim | Condição de pagamento do preço sugerido | análogo a BPROM_CPG |
| BSUG_JRS | NUMBER(6,2) [INFERÊNCIA] | Sim | Juros do preço sugerido | análogo a BPROM_JRS |
| BMARG | NUMBER(6,2) | Sim | Margem bruta (%) — "Margem Bruta" na tela | gan_23f.prg:5130,7965 |
| BMARGL | NUMBER(6,2) [INFERÊNCIA] | Sim | Margem "líquida" ou margem de linha | variante de BMARG |
| BMARGETQ | NUMBER(6,2) [INFERÊNCIA] | Sim | Margem calculada para a etiqueta | padrão `*ETQ` = variante "etiqueta" |
| BGN | NUMBER(6,2) | Sim | "Ganho" (%) — percentual de ganho copiado de FTABFT.TGN | gan_23f.prg:3235,7869 |
| BGN_ANT | NUMBER(6,2) [INFERÊNCIA] | Sim | Ganho (%) anterior à última alteração | padrão `*_ANT` |
| BGNETQ | NUMBER(6,2) [INFERÊNCIA] | Sim | Ganho (%) da etiqueta | padrão `*ETQ` |
| BGNLIM | NUMBER(6,2) [INFERÊNCIA] | Sim | Limite de ganho (%) | nome do campo |
| BLJA | NUMBER(6,2) | Sim | Percentual/flag "loja" copiado de FTABFT.TLJA | gan_23f.prg:3235,7869 |
| BLJAETQ | NUMBER(6,2) [INFERÊNCIA] | Sim | Percentual "loja" da etiqueta | padrão `*ETQ` |
| BLJP | NUMBER(6,2) | Sim | Percentual copiado de FTABFT.TLJP | gan_23f.prg:3235,7869 |
| BLTA_ANT | NUMBER [INFERÊNCIA] | Sim | Valor "LTA" anterior (não identificado com certeza) | apenas nome do campo |
| BADM | NUMBER(6,2) | Sim | Taxa/percentual administrativo copiado de FTABFT.TCPG (contexto de cartão/financeira) | gan_23f.prg:3235,3276 |
| BADM_ANT | NUMBER(6,2) [INFERÊNCIA] | Sim | Taxa administrativa anterior | padrão `*_ANT` |
| BADDETQ | NUMBER [INFERÊNCIA] | Sim | Acréscimo (%) na etiqueta | padrão `*ETQ` |
| BADD | NUMBER [INFERÊNCIA] | Sim | Acréscimo (%) | nome do campo |
| BMKP_GER | NUMBER(6,2) [INFERÊNCIA] | Sim | Markup "gerência" | nome do campo |
| BMKP_GN | NUMBER(6,2) [INFERÊNCIA] | Sim | Markup "ganho" | nome do campo |
| BMKP_VEN | NUMBER(6,2) [INFERÊNCIA] | Sim | Markup "venda" | nome do campo |
| BVENETQ | NUMBER [INFERÊNCIA] | Sim | Valor de venda da etiqueta | padrão `*ETQ` |
| BVENLIM | NUMBER [INFERÊNCIA] | Sim | Limite de venda | nome do campo |
| BGERETQ | NUMBER [INFERÊNCIA] | Sim | Valor "gerência" da etiqueta | padrão `*ETQ` |
| BGERLIM | NUMBER [INFERÊNCIA] | Sim | Limite de gerência | nome do campo |
| BALIQICM | NUMBER(6,2) | Sim | Alíquota de ICMS embutida no preço | carga_ora.prg:742 |
| BIPI | NUMBER(6,2) | Sim | Alíquota/valor de IPI | nome + uso fiscal genérico |
| BPIS | NUMBER(6,2) | Sim | Alíquota/valor de PIS | idem |
| BCONFINS | NUMBER(6,2) | Sim | Alíquota/valor de COFINS | idem |
| BISS | NUMBER(6,2) | Sim | Alíquota/valor de ISS | idem |
| BIOF | NUMBER(6,2) | Sim | Alíquota/valor de IOF | idem |
| BCOMIS_E | NUMBER(6,2) [INFERÊNCIA] | Sim | Comissão "empresa"/estendida | nome do campo |
| BCOMISR | NUMBER(6,2) [INFERÊNCIA] | Sim | Comissão "representante"/revenda | nome do campo |
| BCOMISV | NUMBER(6,2) | Sim | Comissão do vendedor (%) | gan_23f.prg:9075 |
| BRETER | NUMBER/BOOLEAN [INFERÊNCIA] | Sim | Indicador/valor de retenção tributária | nome do campo |
| BGOLD | CHAR(1)/BOOLEAN [INFERÊNCIA] | Sim | Flag de participação em programa "Gold" | nome do campo |
| BFOR_PED | NUMBER(7) | Sim | Número do pedido de compra que originou o custo (memória de custo) | encargos.prg:80,110,248 |
| BFOR_PR_AV | NUMBER(13,2) | Sim | Preço à vista do fornecedor/custo de reposição na origem | encargos.prg:80,112 |
| BFOR_MERC | NUMBER(13,2) | Sim | Valor de mercadoria do fornecedor na origem | encargos.prg:81,113 |
| BFOR_FT | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor de frete do fornecedor na origem | encargos.prg:81,114 |
| BFOR_IPI | NUMBER(13,2) | Sim | Valor de IPI do fornecedor na origem | encargos.prg:81,115 |
| BFOR_ICM | NUMBER(13,2) | Sim | Valor de ICMS do fornecedor na origem | encargos.prg:81,116 |
| BAPROV | CHAR(10) [INFERÊNCIA] | Sim | Usuário aprovador da alteração (preenchido condicionalmente) | ganlib2.prg:84646 (`repl baprov with ... sen_nome`) |
| BUSER | CHAR(10) | Sim | Usuário responsável pela última alteração do preço | altprserv.prg:305, gan_23f.prg |
| BDTIN | DATE | Sim | Data de início de vigência do preço | nome do campo, uso com bdtend |
| BDTEND | DATE | Sim | Data de fim de vigência do preço | altprserv.prg:299 (contexto BPRLIM) |
| BDTULTALT | DATE | Sim | Data da última alteração | nome do campo |
| DATAREVTBE | DATE [INFERÊNCIA] | Sim | Data de revisão da tabela (BE?) | nome do campo |
| MD5 | CHAR(32) [INFERÊNCIA] | Sim | Hash MD5 de controle de integridade do registro | nome do campo |
| SR_RECNO | NUMBER | Sim | Campo técnico de migração Oracle — RECNO original do DBF | padrão comum a várias tabelas migradas (`sr_recno`) |

### Relacionamentos
- BNUM + BFILIAL + BCOD → FCARP_CP (carrinho de compra) — usado para localizar preço do item no carrinho (`caixa_lib.prg:36696`: `DTAB, DFILGQ, DCOD`)
- BCPG / BPROM_CPG / BSUG_CPG → TCPG_VEN.VCOD — condição de pagamento
- BCOD/BPROD → ECADMAT/MAT — cadastro de produto
- BFOR_PED → pedido de compra (cabeçalho de compra, não identificado neste domínio)
- Relaciona-se com FTABFT (tabela de "fórmula"/fator de margem) — campos BGN, BLJP, BLJA, BADM são copiados de FTABFT.TGN/TLJP/TLJA/TCPG (`gan_23f.prg:3235`)
- FTAB_ACESS.ALIBPR controla se o usuário logado pode gravar BPRECO1/BGN/BGNETQ abaixo dos limites de custo

### Rotinas .prg relevantes
- `api-pricing.prg` — API de consulta/gravação de preços (endpoint de precificação)
- `api-pricing-byterm.prg` — variante da API de preços por prazo/condição
- `api-product.prg` — consulta de produto com preço
- `altprserv.prg` — alteração de preço de serviços (garantia estendida etc.)
- `gan_23f.prg` — tela de manutenção/cadastro de tabela de preços (CRUD completo, telas 7900-10000+)
- `encargos.prg` — cálculo de encargos/margem a partir da memória de custo do fornecedor (BFOR_*)
- `cpprom.prg` — rotina de promoções por tabela/produto
- `caixa_lib.prg` — consulta de preço no ponto de venda (PDV)

### Observações / Inferências assumidas
- Não há DDL Oracle disponível; tipos/tamanhos de vários campos percentuais e monetários são inferidos por convenção do sistema (campos de preço em NUMBER(13,2), percentuais em NUMBER(6,2)), não confirmados por catálogo.
- Muitos campos têm padrão de sufixo `ETQ` ("etiqueta") repetindo a mesma métrica em contexto de exibição de etiqueta de preço em loja — significado exato de cada um não pôde ser confirmado individualmente, apenas por analogia de nome.
- `BLIN`, `BCAT`, `BDESC` aparecem referenciados em WHERE/SELECT mas não foi encontrado ponto de gravação (`REPL`) explícito nesta busca — podem ser campos calculados/denormalizados de outra tabela (ECADMAT) em alguns relatórios.

---

## FTABVEN
**Propósito de negócio:** Tabela de vendedores/operadores de PDV, associando o código do vendedor (`VCOD`)/nome (`VNOME`) à tabela de preço (`VTAB`) que ele está autorizado a vender. Usada na autenticação do PDV e do App de vendas para resolver, a partir do login do vendedor, qual tabela de preço (FTABPR.BNUM) deve ser aplicada.
**Prefixo de campos:** `V`
**Chave de consulta / índice principal:** Ordem 4 = `VNOME` (confirmado em `api-authentication.prg:144-145`, `caixa_at.prg:3379-3381`, `gan_23f.prg:44426-44427`: `dbseek(padr(sen_nome,10))`). Existem outras ordens numeradas (ordem usada e restaurada em `caixa_at.prg:3373-3388`) mas apenas a 4 (por nome) foi identificada com certeza pelo código.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| VCOD | CHAR(?) | Não | Código do vendedor | api-authentication.prg:721-722 |
| VNOME | CHAR(10) | Não | Nome/login do vendedor (padded a 10 posições) | api-authentication.prg:145, caixa_at.prg:3381 |
| VTAB | CHAR(2) | Sim | Código da tabela de preço (FK → FTABPR.BNUM) atribuída ao vendedor | api-authentication.prg:724,734 |

### Relacionamentos
- VTAB → FTABPR.BNUM — tabela de preço autorizada para o vendedor
- VNOME → GANSENHA.SNOME — usuário/senha do sistema (`gan_23f.prg:2459`: `gansenha->(dbseek(padr(FTABVEN->VNOME,10)))`)
- VNOME/VCOD → FRSAID.STAB (venda), usado em validações de estorno/cancelamento por vendedor (`cancelacartao.prg:1226-1227`)

### Rotinas .prg relevantes
- `api-authentication.prg` — autenticação de vendedor via API, resolve tabela de preço do vendedor
- `caixa_at.prg` — caixa de autoatendimento, busca nome do vendedor por código
- `caixa.prg` — abertura de caixa, carrega FTABVEN em memória
- `cancelacartao.prg` — validação de permissão de cancelamento por vendedor/tabela
- `forcapack.prg` — força pacote/kit, busca por tabela do carrinho

### Observações / Inferências assumidas
- Apenas 3 campos foram encontrados referenciados no código (`VCOD`, `VNOME`, `VTAB`). É provável que existam campos adicionais na tabela física (ex.: filial, data de cadastro) que nunca são lidos/gravados via `ALIAS->CAMPO` nas rotinas pesquisadas — não incluídos por falta de evidência.
- Tamanho de VCOD não confirmado; inferido como texto curto por padrão de outros códigos de vendedor no sistema.

---

## FTABCEL
**Propósito de negócio:** Tabela de preços/comissionamento de planos de celular (pós-pago/controle), usada pelo módulo de venda de linhas móveis (parceria com operadoras). Relaciona tabela de venda, produto (aparelho/chip), operadora e plano ao preço e às regras de comissionamento/rebate financeiro. Alimentada por importação de arquivo (`imp_celular.prg`, "Importação de Arquivos de Planos de Celulares").
**Prefixo de campos:** `C`
**Chave de consulta / índice principal:** Ordem 1 = `CTAB + CCOD + COPER + CCODPLA` (`imp_celular.prg:716`: `DbSeek(cTABELA_VENDA+cCOD_PRODUTO+cOPERADORA+cCOD_PLANO)`). Ordem 2 = `CCOD + COPER` (`gan_23f.prg:24300-24302`, `24324-24334`). Ordem 3 = `COPER + CTIP` (`gan_23f.prg:13125`: `dbseek(padr(fcadcel->eoper,10) + fcadcel->etip)`; `24300`: `DbSeek(pOper)`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| CTAB | CHAR(?) | Não | Tabela de venda | imp_celular.prg:716 (cTABELA_VENDA) |
| CCOD | CHAR(14) [INFERÊNCIA] | Não | Código do produto (aparelho/chip/plano) | gan_23f.prg:24293,24300-24334 |
| COPER | CHAR(10) | Não | Código da operadora (FK → FOPECEL) | gan_23f.prg:24292-24303, imp_celular.prg:716 |
| CCODPLA | CHAR(?) | Sim | Código do plano de celular | imp_celular.prg:716 (cCOD_PLANO) |
| CCODPLACAL | CHAR(?) [INFERÊNCIA] | Sim | Código do plano usado no cálculo (pode divergir do comercial) | nome do campo, padrão de CCODPLA |
| CCODREB | CHAR(?) [INFERÊNCIA] | Sim | Código de rebate | nome do campo |
| CTIP | CHAR(?) | Sim | Tipo (usado junto de COPER na ordem 3, ligado a FCADCEL.ETIP) | gan_23f.prg:13125 |
| CPRECO | NUMBER(13,2) | Sim | Preço do plano/pacote | nome do campo |
| CPRICING | NUMBER/CHAR [INFERÊNCIA] | Sim | Indicador ou valor de precificação (pricing) | nome do campo |
| CMODAL | CHAR(?) [INFERÊNCIA] | Sim | Modalidade (pré-pago/pós-pago/controle) | nome do campo |
| CREBFIN | NUMBER(13,2) [INFERÊNCIA] | Sim | Rebate financeiro (valor repassado pela operadora) | nome do campo |
| CPG (CCPG) | CHAR(2) [INFERÊNCIA] | Sim | Condição de pagamento associada | padrão CPG de outras tabelas de preço |
| CAVULSO | BOOLEAN/CHAR(1) [INFERÊNCIA] | Sim | Indicador de venda avulsa (sem plano vinculado) | nome do campo |
| CATIVO | BOOLEAN/CHAR(1) [INFERÊNCIA] | Sim | Indicador de registro ativo | nome do campo |
| CDTCAD | DATE | Sim | Data de cadastro | nome do campo |
| CDTIN | DATE | Sim | Data de início de vigência | nome do campo (padrão dtin/dtend) |
| CDTEND | DATE | Sim | Data de fim de vigência | nome do campo |
| CUSER | CHAR(10) [INFERÊNCIA] | Sim | Usuário responsável pelo cadastro/alteração | padrão *USER de outras tabelas |

### Relacionamentos
- COPER → FOPECEL — cadastro de operadoras de celular
- CCOD/CTIP → FCADCEL.ECOD/ETIP — cadastro de celulares/planos
- FBVRCEL — tabela de "valores/regras" de celular, consultada em conjunto (`gan_23f.prg:24295,24302,24328,24334`) com a mesma chave OPER+COD
- Alimentada por FCOMCEL — comissão de celular (`imp_celular.prg:136`)

### Rotinas .prg relevantes
- `imp_celular.prg` — importação de arquivos de planos de celular (carga de FTABCEL, FCADCEL, FOPECEL, FCOMCEL)
- `gan_23f.prg` — telas de manutenção de preço/pricing de celular (`CorCelPricing`, região linha 12883-13130 e 24280-24340)
- `ganlib1.prg`, `ganlib2.prg` — rotinas de apoio ao módulo de celular
- `loja.prg` — tela de venda em loja com consulta a planos de celular

### Observações / Inferências assumidas
- Vários campos (CMODAL, CPRICING, CAVULSO, CATIVO, CCPG) têm significado inferido apenas pelo nome — não há atribuição/leitura direta capturada no grep que confirme o tipo de dado; convém validar via amostra de dados reais antes de reescrever o sistema.
- O tamanho de CCOD foi assumido em 14 posições por analogia ao domínio geral de código de produto do GAN (mesmo padrão de FTABPR.BCOD), não confirmado especificamente para celular.

---

## FTAB_ACESS
**Propósito de negócio:** Tabela de controle de acesso de usuários à manutenção de preços — define, por usuário (`ANOME`), quais linhas de produto (`ALINHA`) e tabelas de preço (`ATAB`) ele pode visualizar/alterar em FTABPR, e se ele tem autorização especial para liberar preço abaixo do custo (`ALIBPR`). Usada tanto na tela de manutenção de tabela de preços (`gan_23f.prg`) quanto na API de autenticação (`api-authentication.prg`) e em telas de estoque/relatórios que restringem dados por linha de produto.
**Prefixo de campos:** `A`
**Chave de consulta / índice principal:** Ordem 1 = `ANOME` (padded 10) — confirmado em `api-authentication.prg:295-296` (`dbSeek(PadR(cLogin,10))`), `estoqmin.prg:201`, `forcapack.prg:148`, dezenas de ocorrências em `gan_1.prg` (`dbseek(alltrim(sen_nome))`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ANOME | CHAR(10) | Não | Nome/login do usuário do sistema (chave de acesso) | api-authentication.prg:295-296, gan_1.prg (múltiplos) |
| AUSER | CHAR(10) [INFERÊNCIA] | Sim | Usuário que cadastrou/alterou o registro de acesso | padrão *USER |
| ATAB | CHAR(?) | Sim | Lista/string de tabelas de preço (`BNUM`) que o usuário pode acessar, aparentemente concatenada (usada com `AT(...)` sobre a string) | gan_1.prg:60673,60686,60870 |
| ALINHA | CHAR(?) | Sim | Lista de linhas de produto (`BLIN`) liberadas ao usuário; `"*"` = todas as linhas | gan_1.prg:6410-6461, gan_23f.prg:7302-7308, forcapack.prg:306 |
| ALIBPR | CHAR(1) ('S'/'N') | Sim | Flag de "Liberação de Preço" — se `"S"`, o usuário pode gravar preço/ganho abaixo dos limites normais de custo (ex.: metade do custo de reposição) | gan_23f.prg:8008,9755,9906,12230,70027,70212, ganlib2.prg:84646 |
| ANEG | CHAR(?) [INFERÊNCIA] | Sim | Código/flag de "negociação" associado ao usuário | gan_23f.prg:12229,12270 |
| ALIBPR (edição) | — | — | Editável via tela em `gan_23f.prg:12229-12271` junto com ANEG | gan_23f.prg |

### Relacionamentos
- ANOME → GANSENHA.SNOME — usuário/senha do sistema
- ATAB → FTABPR.BNUM (lista de tabelas permitidas, filtro de acesso, não FK direta simples pois é lista concatenada)
- ALINHA → FTABPR.BLIN / ECADMAT.MLINHA (filtro por linha de produto, ex. `mat->mlinha` em `gan_1.prg:6492`)
- ALIBPR condiciona regras de gravação em FTABPR (BPRECO1, BGN, BGNETQ, BPRPROM)

### Rotinas .prg relevantes
- `api-authentication.prg` — validação de acesso do usuário/vendedor na API
- `gan_1.prg` — dezenas de pontos de checagem de permissão por linha/filial (região 6371-63417)
- `gan_23f.prg` — manutenção de preços, valida `ALIBPR`/`ANEG` e filtra por `ALINHA`
- `dailymailmg.prg` — relatório diário por e-mail, filtra gerente por FTAB_ACESS
- `estoqmin.prg`, `forcapack.prg` — restringem consulta/ação por linha de produto do usuário

### Observações / Inferências assumidas
- `ATAB` e `ALINHA` parecem ser campos de texto livre contendo múltiplos códigos separados por espaço (uso de `HB_ATokens(ftab_acess->alinha," ")` em `gan_1.prg:6461` confirma tokenização por espaço) — não são FKs simples, são listas.
- `ANEG` não teve seu domínio de valores identificado com certeza; aparece apenas como campo copiado/editado junto com ALIBPR em uma tela específica.

---

## ETABFRETE
**Propósito de negócio:** Tabela de parametrização de cálculo de frete por empresa, filial, tabela de preço e tipo de transporte. Define se o frete é cobrado (linha branca vs. linha "old"/demais) e os percentuais/valores mínimos aplicáveis. É consultada no fechamento do pedido de venda para decidir se e quanto cobrar de frete (`ExisteTabelaFrete()`, `VaiCobrarFrete()` em `ganlib1.prg`).
**Prefixo de campos:** nenhum prefixo fixo (nomes descritivos completos)
**Chave de consulta / índice principal:** Ordem 2 = `EMPRESA + FILIAL + TABELA + TIPTRANSP`, com fallback em cascata para curinga `"**"` em FILIAL e/ou TABELA (`ganlib1.prg:81744-81761`: tenta filial+tabela específicas → tabela para todas filiais → filial para todas tabelas → coringa total). Ordem 1 também usada (`etabfrete->(dbsetorder(1))` em `ganlib3.prg:57121` sem composição de chave capturada).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| EMPRESA | NUMBER(1) | Não | Código da empresa | ganlib1.prg:81744 (`Str(nEmp,1)`) |
| FILIAL | CHAR(2) | Não | Código da filial, ou `"**"` = curinga "todas as filiais" | ganlib1.prg:81744-81761 |
| TABELA | CHAR(?) | Não | Código da tabela de preço (FK → FTABPR.BNUM), ou `"**"` = curinga | ganlib1.prg:81744-81761 |
| TIPTRANSP | CHAR(5) | Não | Tipo de transporte: `"FP"` (frete próprio/Fast Shop), `"FTC"` (frete terceiro capital), `"FTT"` (frete terceiro território/interior) | ganlib1.prg:81793-81844, 81744 |
| LINHALB | NUMBER(13,2) | Sim | Percentual/valor de frete para "linha branca" (eletrodomésticos de linha branca) | ganlib1.prg:81861 |
| LINLBMIN | NUMBER(13,2) | Sim | Valor mínimo de frete para linha branca | ganlib1.prg:81861 |
| LINHAOLD | NUMBER(13,2) | Sim | Percentual/valor de frete para demais linhas ("old"/outras) | ganlib1.prg:81861 |
| LINOLDMIN | NUMBER(13,2) | Sim | Valor mínimo de frete para demais linhas | ganlib1.prg:81861 |
| OBS | CHAR/VARCHAR2 [INFERÊNCIA] | Sim | Observações do registro | nome do campo |
| SR_RECNO | NUMBER | Sim | Campo técnico de migração Oracle (RECNO original) | padrão comum |

### Relacionamentos
- EMPRESA + FILIAL → GANEMP.GCOD + GANEMP.GFILIAL (`ganlib3.prg:57373`: `GanEmp->( DbSeek( Str(ETabFrete->Empresa,1) + ETabFrete->Filial ) )`)
- TABELA → FTABPR.BNUM
- TIPTRANSP determinado por `FindTipTransp()`, que consulta `SCADGER` (transportadora) e `ECIDENTCEP` (zoneamento de CEP/capital) para decidir FTC vs FTT
- Se `LINHALB=0 .and. LINLBMIN=0 .and. LINHAOLD=0 .and. LINOLDMIN=0` → `VaiCobrarFrete()` retorna `.F.` (frete gratuito/não configurado)

### Rotinas .prg relevantes
- `ganlib1.prg` — `ExisteTabelaFrete()`, `FindTipTransp()`, `VaiCobrarFrete()` (região 81729-81870): núcleo da lógica de cálculo/decisão de frete
- `ganlib2.prg` — apoio ao módulo de vendas, reposiciona registro de ETABFRETE (`DbGoTo`)
- `ganlib3.prg` / `ganlib3_new.prg` / `ganlib3_old.prg` — geração de NFe/CT-e, busca tabela de frete por empresa/filial/tabela/transporte
- `caixa.prg` — abre ETABFRETE no início do caixa
- `ganlib5.prg` — apoio a rotinas de expedição/romaneio

### Observações / Inferências assumidas
- Domínio de TIPTRANSP confirmado como `FP`, `FTC`, `FTT` diretamente no código de `FindTipTransp()`; não há garantia de que sejam os únicos valores possíveis no cadastro.
- Tipo/tamanho de TABELA assumido igual a FTABPR.BNUM (mesma semântica), não confirmado por DDL.

---

## FRETES
**Propósito de negócio:** Cabeçalho da fatura de frete emitida pela transportadora (conta a pagar de frete), vinculando conhecimento de transporte (CT-e / `CONHEC`), fornecedor/transportadora (`SCADGER`) e o título a pagar gerado (`TCTP`). Suporta o fluxo de conferência, contabilização e estorno de faturas de frete.
**Prefixo de campos:** `TF`
**Chave de consulta / índice principal:** Ordem 4 = `TFEMP + TFFIL + TFCODT + TFFAT(8) + TFSERIE` (confirmado em `gan_5d.prg:38937,41470,41761`, `ganlib4.prg:9792`, `gan_5d.prg:52894`). Ordem 1 também usada (chave alternativa não detalhada nos trechos capturados, provavelmente `TFEMP+TFFIL+TFCODT+...` sem série).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| TFEMP | NUMBER(1) | Não | Código da empresa | gan_5d.prg:38937,39826 |
| TFFIL | CHAR(2) | Não | Código da filial | gan_5d.prg:38937,39081 |
| TFCODT | CHAR(6) [INFERÊNCIA] | Não | Código da transportadora (FK → SCADGER) | gan_5d.prg:39436 (`SCADGER->(dbseek(fretes->TFCODT))`) |
| TFFAT | NUMBER(8) | Não | Número da fatura de frete | gan_5d.prg:38937,39081 |
| TFSERIE | CHAR(2) [INFERÊNCIA] | Não | Série da fatura | gan_5d.prg:41761,39803 |
| TFDATA | DATE | Sim | Data de emissão/lançamento | nome do campo |
| TFEMISS | DATE [INFERÊNCIA] | Sim | Data de emissão (possível duplicidade/variante de TFDATA) | nome do campo |
| TFVENC | DATE | Sim | Data de vencimento da fatura | gan_5d.prg:38897,39315 |
| TFVLRFAT | NUMBER(13,2) | Sim | Valor total da fatura | gan_5d.prg:39315 |
| TFVLRMERC | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor de mercadoria/frete tarifado | nome do campo |
| TFVLRDESC | NUMBER(13,2) [INFERÊNCIA] | Sim | Valor de desconto | nome do campo |
| TFQTDVOL | NUMBER(9) [INFERÊNCIA] | Sim | Quantidade de volumes | nome do campo |
| TFQTDC | NUMBER(9) [INFERÊNCIA] | Sim | Quantidade de "conhecimentos"/CT-es agrupados na fatura | nome do campo |
| TFTCTP | BOOLEAN | Sim | Flag indicando se já foi gerado o título a pagar (TCTP) para esta fatura | gan_5d.prg:39010,39150,39184,39242,39261 |
| TFFLAGCTB | BOOLEAN [INFERÊNCIA] | Sim | Flag de contabilização | nome do campo (padrão flag contábil) |
| TFUSER | CHAR(10) [INFERÊNCIA] | Sim | Usuário responsável pelo lançamento | padrão *USER |
| TTIPOFRETE | CHAR(?) | Sim | Tipo de frete da fatura | gan_5d.prg:39045 (`fretes->ttipofrete := cTipoFrete`) |
| SR_RECNO | NUMBER | Sim | Campo técnico de migração Oracle | padrão comum |

### Relacionamentos
- TFCODT → SCADGER (cadastro geral — transportadora/fornecedor) (`gan_5d.prg:39436,39604,39907`)
- TFEMP+TFFIL+TFCODT+TFFAT+TFSERIE → CONHEC (conhecimento de transporte/CT-e) (`gan_5d.prg:39802,39826`)
- TFCODT+TFVENC → TCTP (título de contas a pagar, `tpdtip=='FR'`) (`gan_5d.prg:38880,38897,39242-39245`)
- Vinculação com romaneio: `RTRANSP`/`RROM`/`RFIL` (tabela de romaneio, não detalhada neste domínio) (`gan_5d.prg:39290-39315`)

### Rotinas .prg relevantes
- `gan_5d.prg` — núcleo do módulo de fatura de frete: lançamento, geração de TCTP, contabilização, vínculo com CONHEC/romaneio (região 38700-42100)
- `dh_estornar_fatura.prg` — estorno de fatura de frete
- `canc_fret.prg` — cancelamento de frete
- `ger_reb_nd.prg` — geração de nota de débito relacionada a rebate de frete
- `grava_serie_fatura_frete.prg` — gravação de série da fatura
- `relfretes.prg` — relatório de fretes
- `libcontabil.prg` — contabilização da fatura de frete

### Observações / Inferências assumidas
- Tamanho de TFCODT/TFSERIE inferido por analogia com campos homônimos de outras tabelas fiscais do sistema (SCADGER código curto, série NF 2 caracteres); não confirmado por DDL.
- TFEMISS pode ser um campo legado duplicado de TFDATA ou ter semântica distinta (data de emissão do documento fiscal do frete vs. data de lançamento no GAN) — não foi possível diferenciar com certeza pelo uso encontrado.

---

## SPARAMTO
**Propósito de negócio:** Tabela central de **parâmetros de configuração do sistema por empresa/filial**. Concentra: (1) contadores/sequenciais de numeração de documentos internos (documento interno, romaneio, pré-romaneio, DAV, pré-venda, nota fiscal, nota de débito, ficha de troca, depósito bancário, cupom fiscal); (2) parâmetros de fechamento contábil/estoque mensal (mês/ano de fechamento, flag de fechamento de estoque); (3) parâmetros fiscais de emissão de documentos eletrônicos (séries de NFe/NFCe/NFSe/CT-e/RPS/SAT, tipo de emissão de contingência, data/hora de habilitação de NFCe na filial); (4) parâmetros operacionais de PDV/caixa (IPs de impressoras fiscais e destinos de impressão por terminal, conta corrente e cliente padrão do caixa de autoatendimento); (5) parâmetros de integração (e-mail, EAN Fast Shop, código do fornecedor/cliente EDI da filial). Confirmado como tabela crítica no arquivo consolidado de análises (`_consolidado_analises_legadas.md`), onde `PFECH_M`/`PFECH_A`/`PF_EST` definem a data de corte para apuração de saldo de estoque diário (rotina EST9 / `novo_est_dia.sql`).
**Prefixo de campos:** `P` (maioria) / exceção `MMAIL`
**Chave de consulta / índice principal:** Ordem 1 = `PEMP + PFILIAL` (confirmado em dezenas de pontos: `ajusta_nfe_tz.prg:257-258`, `bi_exporta_estoque.prg:511`, `gan_regua.prg:1130-1132,1178-1182`, `agenda_m.prg:350` — `DbSeek(Str(nfir,1)+ffir)` equivalente a `PEMP+PFILIAL`). Um registro por empresa+filial (parametrização granular por loja/CD).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| PEMP | NUMBER(1) | Não | Código da empresa | agenda_m.prg:350, ajusta_nfe_tz.prg:258 |
| PFILIAL | CHAR(2) | Não | Código da filial | idem, chave composta com PEMP |
| PFECH_M | NUMBER(2) | Sim | Mês de fechamento do estoque (usado com `LAST_DAY`/`LPAD` para calcular data de corte) | consolidado (ANALISE_SPARAMTO_FILIAL20.md), gan_5d.prg (EST9) |
| PFECH_A | NUMBER(4) | Sim | Ano de fechamento do estoque | idem |
| PF_EST | NUMBER(1)/BOOLEAN | Sim | Flag: `1` = data inicial de movimentação é `PFECH_M+1` (dia seguinte ao fechamento); `0`/vazio = a partir do próprio dia do fechamento | consolidado, CORRECAO_FINAL_QUERY.md |
| PFIS_MES | NUMBER(2) | Sim | Mês de referência fiscal (limite para cancelamento/devolução) | canc_dev.prg:214, gan_1.prg:18725 |
| PFIS_ANO | NUMBER(4) | Sim | Ano de referência fiscal | idem |
| PMESUSO | NUMBER(2) | Sim | Mês de uso/competência corrente do sistema (default = mês atual se zero) | rot_dir1.prg:223,389 |
| PDOCINT | NUMBER(9) | Sim | Contador/último número de "Documento Interno" | monitor_id.prg:133, ganlib5.prg:19811 |
| PROMANEIO | NUMBER(9) | Sim | Contador/último número de romaneio | monitor_id.prg:139 |
| PPREROM | NUMBER(9) | Sim | Contador/último número de pré-romaneio | monitor_id.prg:145 |
| PRELDEP | NUMBER(9) | Sim | Contador/último número do depósito bancário (relação de depósito) | monitor_id.prg:127 |
| PNUM_DAV | NUMBER(9) | Sim | Contador/último número de DAV (Documento Auxiliar de Venda) | monitor_id.prg:151 |
| PNUM_PVEN | NUMBER(9) | Sim | Contador/último número de pré-venda | monitor_id.prg:157 |
| PTROCA | NUMBER(9) | Sim | Contador/último número de "Ficha de Trocas" | monitor_id.prg (ConsultaId "TROCAS") |
| PREQ | NUMBER(9) | Sim | Contador de requisição/nota fiscal (uso comentado/legado em gan_1.prg) | gan_1.prg:67565-67566 (código comentado) |
| PNF | NUMBER(9) | Sim | Contador/última nota fiscal gerada | atrasocd.prg:92,101 |
| PNF_B | NUMBER(9) | Sim | Contador de nota fiscal — série/modelo B | ganlib2.prg:11167, ganlib5.prg:19803 |
| PNF_E | NUMBER(9) | Sim | Contador de nota fiscal — série/modelo E | gan_1.prg:15380, ganlib5.prg:19797 |
| PNFCE | NUMBER(9) | Sim | Contador/último número de NFC-e | ganlib5.prg:19814 |
| PNFEMIT | NUMBER(9) | Sim | Contador de notas fiscais emitidas (usado em rotina de "congela" nota) | congela.prg:51,62 |
| PNFEMIT_E | NUMBER(9) | Sim | Contador de notas fiscais emitidas — variante "E" | gan_1.prg:15379 |
| PNFS_NFE | BOOLEAN | Sim | Flag: filial emite NFS-e via NFe (integração) | gan_1.prg:15253,15377 |
| PSERIE | CHAR(2) | Sim | Série padrão de nota fiscal da filial | ganlib2.prg:11039-11040 |
| PSERIE_CT | CHAR(2) | Sim | Série de CT-e | ganlib2.prg:53758-53760 |
| PSERIE_DNF | CHAR(2) | Sim | Série de Nota de Débito/DANFE complementar | ganlib2.prg:53782-53784 |
| PSERIE_MF | CHAR(2) | Sim | Série do "MF" (cupom fiscal/ECF) | ganlib2.prg:53763-53765 |
| PSERIE_NFC | CHAR(2) | Sim | Série de NFC (cupom/consumidor) | ganlib2.prg:53776-53778 |
| PSERIE_RPS | CHAR(2) | Sim | Série de RPS (Recibo Provisório de Serviço) | gan_1.prg:15238,15373 |
| PSERIE_SAT | CHAR(2) | Sim | Série do SAT (equipamento fiscal) | ganlib2.prg:53770-53772 |
| PSERIENFCE | CHAR(2) | Sim | Série de NFC-e | ganlib1.prg:15599, revisor_nfe.prg:84 |
| PSERIENFE | CHAR(2) | Sim | Série de NFe | emiss_nfcompl.prg:3575,3720 |
| PSERIENFES | CHAR(2) | Sim | Série de NFe de serviço (FNFSERV) | gan_467.prg:13974 |
| PTPEMISNFE | CHAR(1) | Sim | Tipo de emissão de NFe (`"1"`=normal, outro=contingência) — usado em `hNfe_Cabecalho:TPEMIS` | ganlib3.prg:21181,21373 |
| PDTNFCE_CE | DATE | Sim | Data em que a NFC-e foi habilitada na filial (contingência) | caixa_lib.prg:38944-38945 |
| PHRNFCE_CE | CHAR(8) [INFERÊNCIA] | Sim | Hora em que a NFC-e foi habilitada na filial | caixa_lib.prg:38945 |
| PDTRPS | DATE | Sim | Data de início de emissão de RPS na filial | gan_1.prg:15237,15253 |
| PDTRPS (data corte) | — | — | Usada para decidir regras fiscais por data | gan_1.prg:15253 |
| PCHEQUE | NUMBER(8) | Sim | Contador/último número de cheque | gan_5d.prg:20800 |
| PCONG | NUMBER(9) [INFERÊNCIA] | Sim | Nota fiscal "congelada" (nota fiscal travada aguardando liberação, ex.: por atraso de CD) | atrasocd.prg:100,129 |
| PCUPON | CHAR/NUMBER [INFERÊNCIA] | Sim | Referência a cupom (uso apenas em comentário, código comentado) | ganlib2.prg:66908 |
| PINVENT | BOOLEAN | Sim | Flag: filial em modo de inventário (bloqueia operações normais de estoque) | gan_1.prg:69168,69174 |
| PNUMCC | NUMBER [INFERÊNCIA] | Sim | Código do cliente do site (SCADGERSITE) — numeração relacionada | monitor_id.prg:192 |
| PNUMP | NUMBER [INFERÊNCIA] | Sim | Numeração relacionada a SCADGER (cliente/fornecedor) | monitor_id.prg:185 |
| PNUM_ND | NUMBER(9) | Sim | Contador/último número de Nota de Débito (usado em incentivo/comissão) | fincentivo.prg:5054-5055 |
| PCLI_CX_AT | CHAR(7) | Sim | Código do cliente padrão (SCADGER) usado pelo caixa de autoatendimento | gan_regua.prg:1178-1189 (`GetCodCli_CaixaAt`) |
| PCONTA_CX | CHAR(?) | Sim | Conta corrente/código de caixa vinculado à filial | gan_regua.prg:1120-1137 |
| PDOCRE | CHAR/NUMBER [INFERÊNCIA] | Sim | Documento de referência (usado em rotina de troco/caixa) | caixa_lib.prg:5312,5346 |
| PDOCRS | CHAR(11) [INFERÊNCIA] | Sim | Código de "unidade" (usado como `alltrim(left(pdocrs,10/11))`) | agenda_m.prg:351, caixa.prg:2337 |
| PLETRACC | CHAR(1) | Sim | Letra de controle para geração de código de cliente no site (SCADGERSITE), intervalo válido "K,L,M,N" | monitor_id.prg:191 |
| PLETRAP | CHAR(1) | Sim | Letra de controle rotativa (K→L→...) para numeração de algum documento | ganlib2.prg:11537,11593 |
| PLETRAS | CHAR(1) | Sim | Letra de controle rotativa (A→B→...) para numeração de algum documento | ganlib2.prg:11614-11618 |
| PCOD | CHAR(6) [INFERÊNCIA] | Sim | Código do fornecedor/cliente (SCADGER) associado à filial, usado em integração EDI e bloqueio de filial | edi.prg:379, gan_abce.prg:39105,39361 |
| PCODBARFS | CHAR(13) [INFERÊNCIA] | Sim | Código de barras (EAN) padrão Fast Shop da filial | monitor_id.prg:177 |
| MMAIL | CHAR(?) [INFERÊNCIA] | Sim | Configuração de "NetMail" (endereço/servidor de e-mail da filial) | monitor_id.prg:171 |
| PIMP_1 … PIMP_9 | CHAR(?) | Sim | Destino/configuração de impressora por número de terminal/PDV (1 a 9) | ganlib1.prg:21251,29860-29877,34886, fincentivo.prg:95 |
| PIMP_PCTE | CHAR(?) | Sim | Configuração de impressão de comprovante de pacote (Click and Collect) | caixa_lib.prg:42521, ganlib3.prg:34325 |
| PIMP_PDF | CHAR(?) [INFERÊNCIA] | Sim | Configuração de impressão em PDF | nome do campo, padrão PIMP_* |
| PCFPRT1 … PCFPRT9 | CHAR(?) [IP] | Sim | Endereço IP do computador de fechamento de caixa/cupom fiscal por terminal (1 a 9) | caixa_ecf.prg:3549-3553,6590, ganlib1.prg:78034-78074 |
| PCFPRTU | CHAR(?) [IP] | Sim | Endereço IP "outro"/último terminal de fechamento de caixa | caixa_ecf.prg:3549-3553, ganlib1.prg:78066 |
| PUSERD5 | CHAR(?) [INFERÊNCIA] | Sim | Parâmetro de usuário/tabela usado por "regra" (`Regua`) — nome sugere associação a uma versão/campo "D5" | caixa_lib.prg:31769 |

### Relacionamentos
- PEMP + PFILIAL → GANEMP.GCOD + GANEMP.GFILIAL (relação 1:1 — parâmetros por filial cadastrada)
- PCLI_CX_AT / PCOD → SCADGER (cliente/fornecedor padrão da filial)
- PSERIE* → usados como componente de chave em FRSAID/ERENT/CONHEC/FNFSERV (documentos fiscais)
- Contadores (PDOCINT, PROMANEIO, PNF, PNUM_ND etc.) são referenciados/exibidos por `ConsultaId()` em `monitor_id.prg`, que parece ser uma camada de abstração que hoje pode estar migrada para sequences Oracle independentes (comentários `//APOLL0 - SPARAMTO - MODIFICADO` sugerem migração em andamento desses contadores para fora de SPARAMTO)
- PFECH_M/PFECH_A/PF_EST governam a consulta de saldo de estoque (ESTOQ/EMOVIMTO) na rotina EST9 (ver `_consolidado_analises_legadas.md`)

### Rotinas .prg relevantes
- `ganlib1.prg`, `ganlib2.prg`, `ganlib3.prg` (+ variantes `_new`/`_old`) — geração de documentos fiscais eletrônicos (NFe/NFCe/CT-e/RPS), consomem quase todos os campos de série/contingência
- `caixa_lib.prg`, `caixa_ecf.prg`, `caixa_at.prg` — operação de PDV/caixa, usam PCFPRT*, PIMP_*, PDTNFCE_CE
- `monitor_id.prg` — painel de monitoramento de contadores/sequenciais por filial (`ConsultaId`)
- `gan_regua.prg` — funções utilitárias `GetContaCx()`/`GetCodCli_CaixaAt()` que leem parâmetros de caixa
- `atrasocd.prg`, `canc_dev.prg` — usam PFIS_MES/PFIS_ANO/PCONG para regras de prazo/cancelamento
- `cadagenda.prg` — tela de agendamento, abre SPARAMTO extensivamente (10+ ocorrências)
- `ajusta_nfe_tz.prg` — ajuste de fuso horário de NFe usando parâmetros da filial

### Observações / Inferências assumidas
- Vários comentários no código (`//APOLL0 - SPARAMTO - MODIFICADO`) indicam que campos de numeração sequencial (PDOCINT, PROMANEIO, PNF, PNUMCC, PNUMP etc.) estão sendo **substituídos** por uma função centralizada `ConsultaId()`/sequence Oracle — ou seja, SPARAMTO pode estar em transição de "guardar o último número usado" para apenas registrar parâmetros não numéricos. Isso é relevante para quem for reescrever o sistema: a numeração pode já não depender fisicamente destes campos em produção atual.
- Tamanhos de campos monetários/numéricos de contadores foram inferidos como `NUMBER(9)` por padrão de numeração de documento no sistema; não confirmados por DDL.
- Não foi possível confirmar type/tamanho exato de PCUPON, PDOCRE, PNUMCC, PNUMP, PUSERD5, MMAIL — uso encontrado é indireto (via variável interpolada em nome de campo, ex. `"sparamto->pimp_"+str(prt,1)`), o que reforça a leitura dinâmica de nome de campo mas não define tipo.
- Podem existir campos adicionais em SPARAMTO não capturados porque nunca são referenciados via `SPARAMTO->CAMPO` explícito nos `.prg` da raiz pesquisada (podem ser usados apenas via SQL cru em outros módulos/relatórios fora do escopo varrido).

---

## QLOC
**Propósito de negócio:** Tabela **ESTOQLOC** (nome real em Oracle, confirmado por `IsTableOracle("ESTOQLOC")` em `lib_bi.prg:3476`, usada sob o alias `QLOC`) que detalha o **saldo de estoque por localização física** (rua/box) dentro de cada filial, complementando a tabela agregada `ESTOQ`. Cada registro representa a quantidade de um produto em uma rua específica do CD/loja, com quantidades bloqueadas (reservas) e pendências de nota fiscal. É consultada extensivamente em rotinas de correção de estoque, reserva, cubagem e exportação para BI.
**Prefixo de campos:** `L` (quantidade/localização) e `M`/`FNOM` (descritivos, aparentemente providos por join/view Oracle sobre o cadastro de produto)
**Chave de consulta / índice principal:** Ordem 1 = `LFIR(1) + LFIL(2) + LCOD(14) + LRUA(1)` — inferido a partir de `qloc->(dbseek("1"+tmp_tot->filial+tmp_tot->prod+"D"))` (`lib_bi.prg:3471`, onde `"D"` é a rua) e de `apura_cub_estoque.prg:60,114`: `DBSeek( Str(hGANEMP["GCOD"],1) + hGANEMP["GFILIAL"] )` (busca parcial por empresa+filial) e `expmclane.prg:42`: `dbseek(str(qloc->lfir,1)+qloc->lfil+qloc->lcod)`.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| LFIR | NUMBER(1) | Não | Código da empresa | cor_est3.prg:273,312; ext_spc.prg:67 |
| LFIL | CHAR(2) | Não | Código da filial | cor_est3.prg:274,313 |
| LCOD | CHAR(14) | Não | Código do produto (EFAB+ECOD, mesmo domínio de ESTOQ) | cor_est3.prg:275,314; apura_cub_estoque.prg:72,126 |
| LRUA | CHAR(1) | Não | Rua/localização física do estoque (A, D, J, K, M etc. — mesmo domínio de ESTOQ.ERUA_*) | cor_est3.prg:276,315; cor_est2.prg:262-263,466-479 |
| LBOX | CHAR(2) | Sim | Posição/caixa dentro da rua | cor_est3.prg:277,316 |
| LQTE_ATU | NUMBER(9) | Sim | Quantidade atual em estoque nesta localização | apura_cub_estoque.prg:210,214; cor_est2.prg:262-263 |
| LQTE_INI | NUMBER(9) | Sim | Quantidade inicial (saldo de abertura) | expmclane.prg:38,45 |
| LBLOQ1 | NUMBER(9) | Sim | Quantidade bloqueada/reservada — tipo 1 | cancelareserva.prg:849, cgigan_metodo.prg:408-463, cor_est2.prg:262-479 |
| LBLOQ2 | NUMBER(9) | Sim | Quantidade bloqueada/reservada — tipo 2 (ex.: vendas que não são remessa, "MF"/"VF") | edifat.prg:567,648; cor_est2.prg:262-479 |
| LNFPEND | NUMBER(9) | Sim | Quantidade pendente de nota fiscal (divergência a corrigir) | cor_est3.prg:378-380, cor_nfpend.prg:273-295 |
| MDESC | CHAR(?) [via join Oracle] | Sim | Descrição do produto (populada quando `IsTableOracle("ESTOQLOC")`, via join com cadastro de material) | lib_bi.prg:3477, gan_1.prg:80774 |
| MLINHA | CHAR(?) [via join Oracle] | Sim | Linha do produto | lib_bi.prg:3477 |
| FNOM | CHAR(?) [via join Oracle] | Sim | Nome do fabricante do produto | lib_bi.prg:3478 |
| SR_RECNO | NUMBER | Sim | Campo técnico de migração Oracle | padrão comum |

### Relacionamentos
- LFIR+LFIL+LCOD → ESTOQ.EEMP+EFIL+(EFAB+ECOD) — mesma chave conceitual, QLOC é o detalhamento por rua do saldo agregado em ESTOQ
- LFIR+LFIL+LCOD → EMOVIMTO.MEMP+MFIL+MCOD — movimentações de estoque que alimentam o saldo por rua (`expmclane.prg:58-61`)
- LCOD → MAT.MCOD (cadastro de material) — usado para obter cubagem (`apura_cub_estoque.prg:208-214`: `MAT->MCUB`, `MAT->HCUB2`)
- LCOD → EFHPROD (cadastro de produto, ordem alternativa de cubagem) (`apura_cub_estoque.prg:79,133`)
- LFIR+LFIL → GANEMP.GCOD+GFILIAL (`ext_spc.prg:67`)

### Rotinas .prg relevantes
- `apura_cub_estoque.prg` — cálculo de cubagem de estoque por rua/localização
- `cor_est2.prg`, `cor_est3.prg` — rotinas de correção de saldo de estoque por rua (recalculam LQTE_ATU/LBLOQ1/LBLOQ2 a partir de EMOVIMTO)
- `cor_nfpend.prg` — correção de quantidade pendente de nota fiscal (LNFPEND)
- `api-reservation.prg` — reserva de estoque via API, consulta QLOC por filial+produto+rua
- `cancelareserva.prg`, `cgigan_metodo.prg` — cancelamento/ajuste de reserva (LBLOQ1)
- `bi_exporta_estoque.prg`, `lib_bi.prg` — exportação de estoque por localização para BI
- `edifat.prg` — integração EDI de faturamento, lê quantidades danificadas/quebradas e bloqueadas por rua

### Observações / Inferências assumidas
- O nome real da tabela em Oracle é **ESTOQLOC**; `QLOC` é apenas o alias xHarbour histórico (nome curto de 4 caracteres, herdado de limitação de nomes de tabela DBF). Isso é importante para quem for mapear o schema Oracle diretamente.
- `MDESC`, `MLINHA`, `FNOM` só aparecem populados condicionalmente quando `IsTableOracle("ESTOQLOC")` é verdadeiro — sugerindo que, na versão Oracle, a "tabela"/view QLOC já entrega esses campos via JOIN, enquanto na versão DBF legada esses dados vinham de outra tabela (MAT) separadamente. Podem não existir fisicamente na tabela física ESTOQLOC, e sim numa view.
- Tamanho de LCOD assumido em 14 (mesmo padrão de ESTOQ.EFAB+ECOD e FTABPR.BCOD).

---

## DIASIMPRM
**Propósito de negócio:** Parametriza, por filial, em quais dias da semana a "Impressão de Remessa" (documento de romaneio/expedição) deve ocorrer, e quantos dias de antecedência (`DIASIMPRM`) considerar. Tela de cadastro dedicada "CADASTRO DE IMPRESSAO DE REMESSA" (`ganlib3.prg`), acesso restrito a filiais tipo CD e a usuários com permissão específica (regra `_CTRL_CAD_IMP_RM`).
**Prefixo de campos:** nenhum prefixo fixo (nomes descritivos)
**Chave de consulta / índice principal:** `FILIAL` (índice local `Index On Filial TAG "DiasImpr"` sobre cópia local via `SqlParse("SELECT * FROM DIASIMPRM")`, `ganlib3.prg:70968-70975`). Consulta direta também via SQL: `SELECT Filial FROM DIASIMPRM WHERE FILIAL = ?` (`ganlib3.prg:71214`, `lib_m1.prg:8712`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| FILIAL | CHAR(2) | Não | Código da filial (deve ser um CD — validado por `regua("_FILCD")`) | ganlib3.prg:70946-70980 |
| DIASIMPRM | NUMBER(2) | Sim | Quantidade de dias de antecedência para impressão de remessa | ganlib3.prg:70988, lib_m1.prg:8712 |
| DOM | NUMBER(2) | Sim | Indicador/quantidade para domingo | ganlib3.prg:70989 |
| SEG | NUMBER(2) | Sim | Indicador/quantidade para segunda-feira | ganlib3.prg:70990 |
| TER | NUMBER(2) | Sim | Indicador/quantidade para terça-feira | ganlib3.prg:70991 |
| QUA | NUMBER(2) | Sim | Indicador/quantidade para quarta-feira | ganlib3.prg:70992 |
| QUI | NUMBER(2) | Sim | Indicador/quantidade para quinta-feira | ganlib3.prg:70993 |
| SEX | NUMBER(2) | Sim | Indicador/quantidade para sexta-feira | ganlib3.prg:70994 |
| SAB | NUMBER(2) | Sim | Indicador/quantidade para sábado | ganlib3.prg:70995 |

### Relacionamentos
- FILIAL → GANEMP.GFILIAL (`GanEmp->( dbseek("1"+DiasImpRm->Filial ) )`, `ganlib3.prg:70980`)

### Rotinas .prg relevantes
- `ganlib3.prg` (+ `_new`/`_old`/`_old_090926`) — função de cadastro/edição de "Impressão de Remessa" (`edita_impressaorm`, região 70930-71080), única fonte identificada com CRUD completo
- `ganlib4.prg` — leitura de DIASIMPRM via SQL para lógica de expedição (`csql := " Select FILIAL, "+cCol+"  from DIASIMPRM"`)
- `lib_m1.prg` — consulta pontual de `DIASIMPRM` por filial

### Observações / Inferências assumidas
- Não há evidência de campo de empresa (PEMP-like) na chave — parâmetro parece ser só por FILIAL, assumindo empresa única/implícita.
- Significado exato de DOM..SAB como "indicador booleano" vs "quantidade" não é 100% certo — no código são tratados como `Str(x,2)` (numérico formatado), o que sugere quantidade (ex.: nº de dias de antecedência específico por dia da semana) e não apenas um flag S/N; marcado como razoavelmente confiável mas sem confirmação de regra de negócio completa.

---

## CALEND
**Propósito de negócio:** Tabela **CALENDARIO** (nome real Oracle, `ganlib3.prg:71456-71461`) que registra datas de eventos especiais (feriados, datas comemorativas) e se nelas há **coleta** e/ou **entrega** de mercadorias — usada pelo módulo de logística/expedição para bloquear ou ajustar agendamento de frete em datas específicas, por filial/UF/cidade (via tabelas satélite `CALEND_FIL`, `CALEND_UF`, `CALEND_CID`, não documentadas neste domínio por não constarem na lista de tabelas solicitada).
**Prefixo de campos:** nenhum prefixo fixo
**Chave de consulta / índice principal:** `ID_CALEND` (chave primária, usada em `DbGoto`/`DELETE ... WHERE ID_CALEND = ?`, `ganlib3.prg:71469,71569-71587`). Índice secundário observado: `DTOS(Calend->Data)` (comentado, tag "CALENDT", `ganlib3.prg:72015`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| ID_CALEND | NUMBER | Não | Identificador único do evento de calendário (chave primária) | ganlib3.prg:71469,71521,71570-71587 |
| ID_EVENTO_ | NUMBER | Sim | FK para EVENTO_DT (tipo/descrição do evento — feriado nacional, aniversário da loja etc.) | ganlib3.prg:71467,71709 (campo truncado no código-fonte como `ID_EVENTO_`, provavelmente `ID_EVENTO_DT`) |
| DATA | DATE | Sim | Data do evento | ganlib3.prg:71471,71716,72015 |
| COLETA | CHAR(1) ('S'/'N') | Sim | Indica se há coleta de mercadoria nesta data | ganlib3.prg:71472,71717,71727 |
| ENTREGA | CHAR(1) ('S'/'N') | Sim | Indica se há entrega de mercadoria nesta data | ganlib3.prg:71473,71718 |

### Relacionamentos
- ID_EVENTO_ → EVENTO_DT.ID_EVENTO_DT (descrição do evento, `DC_EVENTO`) — `ganlib3.prg:71467,71709`
- ID_CALEND → CALEND_CID (cidades associadas ao evento) — `SELECT CD_CID FROM CALEND_CID WHERE ID_CALEND = ?`, `ganlib3.prg:71899`
- ID_CALEND → CALEND_UF (estados associados) — `DELETE FROM CALEND_UF WHERE ID_CALEND = ?`, `ganlib3.prg:71573`
- ID_CALEND → CALEND_FIL (filiais associadas) — `DELETE FROM CALEND_FIL WHERE ID_CALEND = ?`, `ganlib3.prg:71577`

### Rotinas .prg relevantes
- `ganlib3.prg` (+ `_new`/`_old`/`_old_090926`) — `CadCalendario()`/`edita_calendario()` (região 71420-71730): CRUD completo de calendário de coleta/entrega, incluindo seleção de filiais/UFs/cidades associadas

### Observações / Inferências assumidas
- O nome do campo `ID_EVENTO_` aparece truncado no código-fonte (possível limite de 10 caracteres de nome de campo DBF legado); o nome real em Oracle é provavelmente `ID_EVENTO_DT`, mas isso não foi confirmado diretamente (a tabela relacionada é literalmente `EVENTO_DT`).
- As tabelas satélite `EVENTO_DT`, `CALEND_CID`, `CALEND_UF`, `CALEND_FIL` não fazem parte do escopo solicitado (não estavam na lista de 12 tabelas) e por isso não foram documentadas em detalhe — apenas citadas como relacionamento.

---

## SNOP
**Propósito de negócio:** Cadastro de **Natureza de Operação** (equivalente a CFOP simplificado do sistema GAN) — define o código, descrição e tipo (entrada/saída) de cada natureza de operação usada em notas fiscais, CT-e e NFS-e. É referenciada por praticamente todos os módulos fiscais para validar/exibir a natureza da operação de um documento.
**Prefixo de campos:** nenhum prefixo fixo (nomes curtos: NOP, NOPDESC, NTIP)
**Chave de consulta / índice principal:** Ordem 1 = `NTIP + NOP` (confirmado por dezenas de `DbSeek("S"+cnop)` para saída e `DbSeek("E"+erecomp->renop)` para entrada — `ajusta_nfe_tz.prg:242`, `caixa_ecf.prg:9346-9348`, `corretor_nfe.prg:1236-1241`, `gan_1.prg:34818,35791,35900`).

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| NTIP | CHAR(1) | Não | Tipo da natureza de operação: `"S"` = Saída, `"E"` = Entrada (primeiro componente da chave de busca) | todas as ocorrências de DbSeek("S"+.../"E"+...); gan_23f.prg:51787 (`snop->ntip=='S'`) |
| NOP | CHAR(4) | Não | Código da natureza de operação (equivalente a CFOP) | ERENT.TNOP comentário "SNOP->NOP" (consolidado, tabela ERENT); ganlib1/2/3 diversos |
| NOPDESC | CHAR(?) | Sim | Descrição textual da natureza de operação | consolidado (MAPEAMENTO_HASH_NFE_SERVICO.md: `NATOP` ← `SNOP->NOPDESC`); gan_467.prg:26300,26351 |

### Relacionamentos
- NOP → ERENT.TNOP (natureza de operação na nota fiscal de entrada) — confirmado no consolidado (`_consolidado_analises_legadas.md`, tabela ERENT)
- NOP → FRSAID.SNOP / FRSCOMP.RSNOP (natureza de operação na venda) — `caixa_ecf.prg:9346-9348`
- NOP → ERECOMP.RENOP (natureza de operação em nota de entrada complementar) — `corretor_nfe.prg:1241`
- NTIP+NOP compõe o `natOp`/`NATOP` (tag B04) no XML de NFe de serviço (`hNfe_Cabecalho`), conforme mapeamento documentado no consolidado

### Rotinas .prg relevantes
- `caixa_ecf.prg` — consulta SNOP para impressão de cupom fiscal/ECF
- `corretor_nfe.prg` / `emiss_nfcompl.prg` / `emiss_nfcompl_new.prg` — emissão/correção de NFe, validam natureza de operação
- `cancela_orm.prg` — cancelamento de romaneio, valida NOP
- `ctrc_manual.prg` — emissão manual de CT-e
- `ajusta_nfe_tz.prg` — ajuste de fuso horário de NFe, relaciona SNOP a PDEVCOMP
- `ganlib3.prg` (função `Cabecalho_NFE_Servico`) — geração do XML de NFe de serviço, usa `SNOP->NOPDESC` no campo `natOp`

### Observações / Inferências assumidas
- O campo de tipo foi identificado como `NTIP` (não `CD`, como uma primeira leitura ingênua do código sugeriu — havia contaminação de grep com a tabela distinta `MRPSNOP`, cujos campos `CD`, `DTPROC`, `FILIAL`, `PRODUTO`, `LINHA`, `QTDE_TRANS`, `MSG_LOG` pertencem a **outra tabela** de log de MRP e não a SNOP).
- Tamanho de NOP inferido em 4 caracteres pelo comentário explícito no consolidado (`ERENT | TNOP | C | 4`).

---

## AGE_DET **[TABELA TEMPORÁRIA]**
**Propósito de negócio:** Tabela de trabalho (DBF temporário, recriada a cada execução com `DbCreate(...,"AGE_DET")`) que consolida o **agendamento de instalação/serviço** (entregas com instalação, GI — "Garantia Integral"/serviços técnicos) a partir de `FRSERV`/`FRSERV_TMP`/`TERRALIB`, para exibição em telas de agenda e extração de relatórios (ex.: `gi_rel_os.prg` — extração de OS de instalação por período/e-mail). Não é uma tabela persistente própria; é reconstruída a cada consulta a partir de outras tabelas (FRSERV, notas fiscais, RPS/NFS-e). Existem pelo menos duas estruturas distintas de `AGE_DET` no código (uma mais simples em `gi_rel_os.prg`, outra mais completa em `lib_serv.prg`), pois cada rotina recria a tabela temporária com o layout que precisa.
**Prefixo de campos:** `AG`/`OS_`/campos diversos sem prefixo único (tabela de junção/relatório)
**Chave de consulta / índice principal:** Ordem 1 (`DbSetOrder(1)`) usada para navegação/posicionamento (`gan_23f.prg:34654,35136,35267,35733,35770,36154,36193`); não há evidência de chave de negócio única documentada — parece navegada sequencialmente (`DbGoTop`) na maioria dos usos.

### Campos
| Campo | Tipo (inferido) | Nullable | Descrição | Fonte |
|---|---|---|---|---|
| AGCHECKED | CHAR(1) | Sim | Flag de item "marcado" na tela de agenda | lib_serv.prg:5904 |
| ID_BASEINS | NUMBER(9) | Sim | Identificador da base de instalação | lib_serv.prg:5905 |
| NUM_OS | NUMBER(9) | Sim | Número da Ordem de Serviço | gi_rel_os.prg:133, lib_serv.prg:5906 |
| USER_CAD | CHAR(10) | Sim | Usuário que cadastrou o agendamento | lib_serv.prg:5907 |
| FIL_PED | CHAR(2) | Sim | Filial do pedido de venda | gi_rel_os.prg:127, lib_serv.prg:5908 |
| NUM_PED | NUMBER(7) | Sim | Número do pedido de venda | lib_serv.prg:5909 |
| TAB_PED | CHAR(2) | Sim | Tabela de preço do pedido | lib_serv.prg:5910 |
| FIL_NF | CHAR(2) | Sim | Filial da nota fiscal | lib_serv.prg:5911, gan_23f.prg:43585 |
| NUM_NF | NUMBER(6) | Sim | Número da nota fiscal | gi_rel_os.prg:128, lib_serv.prg:5912 |
| SERIE_NF | CHAR(2) | Sim | Série da nota fiscal | lib_serv.prg:5913 |
| COD_SERV | CHAR(14) | Sim | Código do serviço vendido | gi_rel_os.prg:130, lib_serv.prg:5914 |
| NOMESERV | CHAR(30) | Sim | Nome/descrição do serviço | gi_rel_os.prg:131 |
| CERTIFICAD | CHAR(10) | Sim | Número de certificado (garantia/instalação), usado para vincular a FRSERV | gi_rel_os.prg:145, lib_serv.prg:5915, gan_23f.prg:33953,43583 |
| ID_SITUACA | NUMBER(2) | Sim | Código da situação do agendamento/OS | gi_rel_os.prg:136, lib_serv.prg:5916 |
| DESC_SIT | CHAR(20) | Sim | Descrição da situação | gi_rel_os.prg:137 |
| COD_INSTAL | CHAR(10) | Sim | Código da instalação | lib_serv.prg:5917 |
| EMAIL_INST | CHAR(50) | Sim | E-mail do técnico/instalador | lib_serv.prg:5918 |
| EMAIL_SUPE | CHAR(50) | Sim | E-mail do supervisor | lib_serv.prg:5919 |
| COD_CLIENT | CHAR(7)/CHAR(14) | Sim | Código do cliente (tamanho difere entre as duas estruturas encontradas: 7 em lib_serv.prg, 14 em gi_rel_os.prg) | gi_rel_os.prg:132, lib_serv.prg:5920 |
| AGINSTDIF | CHAR(1) | Sim | Flag de instalação em data diferente da entrega | lib_serv.prg:5921 |
| AG_SEQUENC | NUMBER(3) | Sim | Sequencial do agendamento | lib_serv.prg:5922 |
| OS_OBS1 | CHAR(70) | Sim | Observação 1 da OS | lib_serv.prg:5923 |
| OS_OBS2 | CHAR(70) | Sim | Observação 2 da OS | lib_serv.prg:5924 |
| OS_OBS3 | CHAR(70) | Sim | Observação 3 da OS | lib_serv.prg:5925 |
| OS_HORAINI | CHAR(8) | Sim | Hora de início agendada | lib_serv.prg:5926 |
| OS_DURACAO | CHAR(8) | Sim | Duração estimada do serviço | lib_serv.prg:5927 |
| AGARQGERAD | CHAR(1) | Sim | Flag de arquivo gerado (integração/exportação) | lib_serv.prg:5928 |
| DATA_INSTA | DATE | Sim | Data da instalação/agendamento | gi_rel_os.prg:135, lib_serv.prg:5929 |
| DATA_CAD | DATE | Sim | Data de cadastro (apenas na estrutura de gi_rel_os.prg) | gi_rel_os.prg:134 |
| PER_INSTAL | CHAR(1) | Sim | Período da instalação (M/T/manhã-tarde) | lib_serv.prg:5930 |
| AGTIPO | CHAR(1) | Sim | Tipo de agendamento | lib_serv.prg:5931 |
| AGCEP | CHAR(9) | Sim | CEP do endereço de instalação | lib_serv.prg:5932 |
| AGBAIRRO | CHAR(19) | Sim | Bairro do endereço de instalação | lib_serv.prg:5933 |
| AGENDERE | CHAR(86) | Sim | Endereço completo de instalação | lib_serv.prg:5934 |
| AGETAB | CHAR(2) | Sim | Tabela associada ao agendamento | lib_serv.prg:5935 |
| AGEINST | CHAR(1) | Sim | Flag de instalação agendada | gi_rel_os.prg:126, lib_serv.prg:5936 |
| OSPAI | CHAR(9) | Sim | Número da OS "pai" (hierarquia de OS relacionadas) | lib_serv.prg:5937 |
| OS_STATUS | NUMBER(3) | Sim | Status numérico da OS (performance — usado no relatório de agenda) | lib_serv.prg:5938 |
| PLANOPRIME | CHAR(30) | Sim | Identificação de plano "Prime"/fidelidade associado | lib_serv.prg:5939 |
| PED_VTEX | CHAR(30) | Sim | Número do pedido de origem VTEX (e-commerce) | lib_serv.prg:5940 |
| FIL_RPS | CHAR(2) | Sim | Filial do RPS | gi_rel_os.prg:138 |
| RPS | CHAR(6) | Sim | Número do RPS | gi_rel_os.prg:139 |
| SERIE_RPS | CHAR(2) | Sim | Série do RPS | gi_rel_os.prg:140 |
| DATA_RPS | CHAR(8) | Sim | Data do RPS | gi_rel_os.prg:141 |
| NFSE | CHAR(9) | Sim | Número da NFS-e | gi_rel_os.prg:142 |
| STS_NFSE | CHAR(10) | Sim | Status da NFS-e | gi_rel_os.prg:143 |
| STATUS_SER | CHAR(15) | Sim | Status do serviço | gi_rel_os.prg:144 |
| CHAVE_SAP | CHAR(16) | Sim | Chave de integração SAP | gi_rel_os.prg:146 |
| COD_SAP_SR | CHAR(10) | Sim | Código SAP do serviço/SR | gi_rel_os.prg:147 |
| CLIPAGADOR | CHAR(7) | Sim | Código do cliente pagador (quando diferente do comprador) | gi_rel_os.prg:148 |
| DATAVENDA | CHAR(8) | Sim | Data da venda | gi_rel_os.prg:129 |

### Relacionamentos
- CERTIFICAD → FRSERV (ordem 3) / FRSERV_TMP (ordem 2) — `frserv->(DbSetOrder(3),DbSeek("1"+AGE_DET->CERTIFICAD))` (`ganlib4.prg:650-652`, `gan_23f.prg:33953-33955,43583`)
- FIL_NF + NUM_NF → FRSAID (venda/nota fiscal de saída) — `FRSAID->(DbSeek(str(1,1)+AGE_DET->FIL_NF+str(AGE_DET->NUM_NF,6)+AGE_DET->SERIE_NF))` (`gan_23f.prg:43646`)
- FIL_NF + "I" + NUM_NF → FRSERV (ordem 1) — `gan_23f.prg:43585`
- Populada a partir de FRSERV, FRSERV_TMP, TERRALIB (site de instalação)

### Rotinas .prg relevantes
- `lib_serv.prg` — módulo principal de serviços/instalação (GI), monta AGE_DET completa (região 5727-5941 e outras 10+ variações de estrutura ao longo do arquivo)
- `gan_23f.prg` — telas de agenda de instalação (região 33900-36200 e 43580-43650)
- `gi_rel_os.prg` — extração de relatório de OS de instalação por e-mail/período
- `ganlib4.prg` — apoio à vinculação AGE_DET ↔ FRSERV
- `rot_ins_sac.prg` — rotina de instalação vinculada a SAC

### Observações / Inferências assumidas
- Confirmada como tabela temporária pelo uso direto de `DbCreate(cArqTmp, aStru, "dbfcdx", .t., "AGE_DET")` em pelo menos dois pontos (`gi_rel_os.prg:152`, `lib_serv.prg:5950`), cada um com uma estrutura de campos diferente (lista acima é a **união** das duas estruturas encontradas — nem toda rotina grava todos os campos).
- Não existe uma tabela física `AGE_DET` no Oracle; o nome pode ser usado por convenção/legado, mas os dados de origem reais são `FRSERV`/`FRSERV_TMP`/notas fiscais/RPS.
- Este domínio (tabelas de preço/frete/parâmetros) recebeu AGE_DET por definição do escopo solicitado; sua relação com "frete" é indireta — trata-se de agendamento de **instalação de serviço**, tematicamente próximo de CALEND (calendário de coleta/entrega), mas não é uma tabela de frete propriamente dita.

---

## Diagrama de Relacionamento (Mermaid)

```mermaid
erDiagram
    GANEMP ||--o{ SPARAMTO : "PEMP+PFILIAL"
    GANEMP ||--o{ ETABFRETE : "EMPRESA+FILIAL"
    GANEMP ||--o{ DIASIMPRM : "FILIAL"
    GANEMP ||--o{ QLOC : "LFIR+LFIL"

    FTABPR ||--o{ FTABVEN : "VTAB -> BNUM"
    FTABPR ||--o{ ETABFRETE : "TABELA -> BNUM"
    FTABPR ||--o{ FTAB_ACESS : "ATAB (lista) -> BNUM"
    TCPG_VEN ||--o{ FTABPR : "VCOD -> BCPG"

    FTAB_ACESS ||--o{ FTABPR : "ALIBPR controla gravacao"

    FTABCEL }o--|| FOPECEL : "COPER"
    FTABCEL }o--|| FCADCEL : "CCOD+CTIP"
    FTABCEL ||--o{ FBVRCEL : "COPER+CCOD"

    ETABFRETE }o--|| SCADGER : "TIPTRANSP via transportadora"
    FRETES }o--|| SCADGER : "TFCODT"
    FRETES ||--o{ CONHEC : "TFEMP+TFFIL+TFCODT+TFFAT+TFSERIE"
    FRETES ||--o{ TCTP : "TFCODT+TFVENC"

    SNOP ||--o{ ERENT : "NOP -> TNOP"
    SNOP ||--o{ FRSAID : "NOP -> SNOP"
    SNOP ||--o{ FNFSERV : "NTIP+NOP -> natOp"

    CALEND }o--|| EVENTO_DT : "ID_EVENTO_"
    CALEND ||--o{ CALEND_CID : "ID_CALEND"
    CALEND ||--o{ CALEND_UF : "ID_CALEND"
    CALEND ||--o{ CALEND_FIL : "ID_CALEND"

    QLOC }o--|| ESTOQ : "LFIR+LFIL+LCOD (mesmo saldo, detalhado por rua)"
    QLOC }o--|| EMOVIMTO : "LFIR+LFIL+LCOD"
    QLOC }o--|| MAT : "LCOD -> MCOD (cubagem)"

    AGE_DET }o--|| FRSERV : "CERTIFICAD"
    AGE_DET }o--|| FRSAID : "FIL_NF+NUM_NF+SERIE_NF"

    SPARAMTO ||--o{ FRSAID : "PSERIE* / PNF* usados na emissao de documentos"
    SPARAMTO }o--|| SCADGER : "PCLI_CX_AT / PCOD"

    FTABPR {
        char BNUM PK
        char BFILIAL PK
        char BCOD PK
        number BPRECO1
        char BCPG
        number BMARG
    }
    FTABVEN {
        char VCOD PK
        char VNOME
        char VTAB FK
    }
    FTABCEL {
        char CTAB PK
        char CCOD PK
        char COPER PK
        char CCODPLA
        number CPRECO
    }
    FTAB_ACESS {
        char ANOME PK
        char ATAB
        char ALINHA
        char ALIBPR
    }
    ETABFRETE {
        number EMPRESA PK
        char FILIAL PK
        char TABELA PK
        char TIPTRANSP PK
        number LINHALB
        number LINHAOLD
    }
    FRETES {
        number TFEMP PK
        char TFFIL PK
        char TFCODT PK
        number TFFAT PK
        char TFSERIE PK
        number TFVLRFAT
        boolean TFTCTP
    }
    SPARAMTO {
        number PEMP PK
        char PFILIAL PK
        number PFECH_M
        number PFECH_A
        boolean PF_EST
        char PSERIE
    }
    QLOC {
        number LFIR PK
        char LFIL PK
        char LCOD PK
        char LRUA PK
        number LQTE_ATU
        number LBLOQ1
    }
    DIASIMPRM {
        char FILIAL PK
        number DIASIMPRM
        number DOM
        number SEG
    }
    CALEND {
        number ID_CALEND PK
        number ID_EVENTO_
        date DATA
        char COLETA
        char ENTREGA
    }
    SNOP {
        char NTIP PK
        char NOP PK
        char NOPDESC
    }
    AGE_DET {
        number NUM_OS
        char CERTIFICAD
        char FIL_NF
        number NUM_NF
        char SERIE_NF
    }
```
