# Fase 2 — Regras de Negócio: Base de Vendas, Cupom Fiscal e Metas/Indicadores

> Cobre o mesmo domínio já mapeado em dados na Fase 1
> ([data-model/09-vendas-comissoes-metas-pdv-tef.md](../data-model/09-vendas-comissoes-metas-pdv-tef.md)):
> VMBASE/VMOBJ (base de vendas / objetivo x realizado), CUPON/CUPON_CP (cupom fiscal ECF),
> BLMETAS/BLMETADIST/BLCADIND (metas e indicadores de comissão/boletim).
> Reconstruído lendo o corpo real das funções (não apenas uso de campos) em `ger_vmobj.prg`,
> `manut_cupon.prg`, `blockpack.prg`, `gerencial.prg` (7319 linhas — lido por blocos, funções
> completas onde coube), `acc_extrai_pedvf.prg`, `extrai_vf.prg`, `loja.prg` (27 mil linhas —
> apenas grep dirigido) e funções relevantes extraídas de `ganlib3.prg`/`ganlib5.prg`.

## Aviso importante sobre nomenclatura: "cupom de desconto" não existe como tal

O escopo desta análise foi descrito como cobrindo "cupom de desconto", e o arquivo indicado para
isso foi `manut_cupon.prg`. Após leitura integral do arquivo e cruzamento com o modelo de dados
da Fase 1, **não existe no código um conceito de "cupom de desconto" (voucher promocional)
ligado à tabela `CUPON`**. `CUPON`/`CUPON_CP` são o cabeçalho e os itens do **cupom fiscal**
emitido no PDV (ECF — Emissor de Cupom Fiscal — ou, mais recentemente, NFC-e/SAT), isto é, o
documento fiscal de venda do caixa da loja — não um instrumento de desconto. `manut_cupon.prg`
é uma rotina de manutenção/retentativa da **transmissão do cupom fiscal ao cliente .NET do ECF**
(captura remota do arquivo `.ret` gerado pela impressora fiscal), não uma rotina de validação de
desconto promocional. Um grep amplo por `cupom.*desconto`/`desconto.*cupom` no código-fonte só
encontrou ocorrências textuais soltas em `caixa_ecf.prg`/`caixa_at.prg`, sem uma entidade de
"cupom de desconto" dedicada. **[INFERÊNCIA]** O desconto no GAN é tratado como um valor/percentual
lançado diretamente no pedido (`fcped_cp->dtx_desc`, `VMBASE->BTX_DESC`, ver seção "Desconto e
fixação de preço" abaixo) e não como um código de cupom resgatável — não há SKU/código alfanumérico
de cupom promocional neste subconjunto de arquivos. Esta seção do documento cobre, portanto, o
**cupom fiscal (ECF)** e, separadamente, o **mecanismo de desconto/fixação de preço** que de fato
existe no sistema. Recomenda-se validar com o time de negócio se existe uma "cupom de desconto"
fora deste escopo de arquivos antes de assumir que o conceito não existe no GAN.

## Arquivos sem relação real com este subtema

- **`blockpack.prg`** — apesar de estar na área "vendas/estoque", esta rotina **não tem nenhuma
  relação com VMBASE/VMOBJ/CUPON/BLMETAS**. É uma tela de operação (`blockpack.prg:2-35`) que
  bloqueia/desbloqueia o que o código chama de "Estoque LB" gravando/apagando um registro
  chave-valor `RVAR="BLOCKPACK"` na tabela de parâmetros `GANREGUA` (mesma tabela documentada em
  `data-model/09-...md` como "régua" de configuração). Mensagens literais: `"Atualmente o
  estoque LB esta'"`, `"B L O Q U E A D O "`, `"DESBLOQUEADO"`, `"Estoque LB DESBOQUEADO com
  sucesso."`, `"Estoque LB BOQUEADO com sucesso."` (erros de digitação "DESBOQUEADO"/"BOQUEADO"
  são literais do código, `blockpack.prg:24,32`). **[INFERÊNCIA]** "LB" provavelmente se refere a
  um tipo/linha de produto ou a uma modalidade de operação de estoque cujo nome completo não
  aparece no arquivo; não foi possível confirmar o significado exato. Nenhuma outra rotina do
  escopo consome esse flag diretamente — ele é lido externamente por outras rotinas de estoque
  fora do escopo desta análise. **Fonte:** `blockpack.prg:1-35`.

- **`loja.prg`** (27.059 linhas, maior arquivo do sistema — tela de PDV) — grep dirigido por
  `vmbase|vmobj|cupon|blmetas|blmetadist|blcadind` retornou apenas **5 ocorrências**, todas do
  campo `frsaid->scupon` (um número de NF de cupom gravado no cabeçalho da nota de saída,
  usado em `loja.prg:22993-23018` para localizar o pedido de origem de um item devolvido/trocado
  quando a busca direta por NF+pedido falha). Não há uso de alias `cupon->`, `vmbase->`,
  `vmobj->`, `blmetas->` em `loja.prg`. Ou seja, **o PDV (loja.prg) não lê nem grava diretamente
  nenhuma dessas tabelas** — a alimentação de VMBASE a partir das notas fiscais geradas no PDV
  acontece de forma assíncrona/batch pelo motor `gerencial.prg` (ver seção VMBASE abaixo), não
  em tempo real durante o atendimento. **Fonte:** grep em `loja.prg`, ocorrências em
  `loja.prg:22993,23001,23012,23013,23375`.

- **`acc_extrai_pedvf.prg`** e **`extrai_vf.prg`** — são relatórios de **conferência contábil de
  Venda Futura/Mercadoria Futura (VF/MF) pendentes de remessa**, operando sobre `TLOJVF`/
  `TLOJVFCP`/`FRSAID`/`FRSDV`/`ERENT`/`ERECOMP`/`FCPED_CP` (extração para CSV + e-mail). Tocam
  a tabela `TLOJVF` (fora do escopo VMBASE/VMOBJ/CUPON/BLMETAS, documentada no data-model como
  parte do domínio de PDV/TEF) mas **não leem nem gravam em `VMBASE`, `VMOBJ`, `CUPON` ou
  `BLMETAS`**. São incluídos aqui apenas por terem sido explicitamente apontados no escopo;
  documentados resumidamente na seção "Extração de VF/MF pendente" ao final, mas não fazem parte
  do núcleo de regras de base de vendas/cupom/metas. **Fonte:** `acc_extrai_pedvf.prg:1-415`,
  `extrai_vf.prg:1-728` (arquivos lidos por inteiro).

---

## VMBASE — o que é e como é populada

### Confirmação do propósito

`VMBASE` é confirmada pelo próprio comentário do código como **"a base para todas as entradas
gerenciais"**: a função central que a alimenta traz o comentário `// Funcao utilizada pelo
gan_89.prg e gerencial.prg (Padronizada) que gera todos os registros de entrada no VMBASE`
(`gerencial.prg:2985`). Não é a tabela transacional do pedido — é uma **base analítica derivada**,
recalculada a partir de três fontes transacionais distintas, cada uma tratada por uma função
dedicada dentro de `gerencial.prg`:

| Função | Linhas | Fonte transacional | Tipo de evento |
|---|---|---|---|
| `Gera_VMBase_FrSaid` | `gerencial.prg:2986-4866` | `FRSAID`/`FRSCOMP` (nota fiscal de saída) | Venda (item de NF) |
| `Gera_VMBase_Erent` | `gerencial.prg:4866-5854` | `ERENT`/`ERECOMP` (nota de entrada/devolução) | Devolução |
| `Gera_VMBase_Servico` | `gerencial.prg:5854-7159` | `FRSERV` (serviço/garantia/seguro) | Venda de serviço |

As três são disparadas por `ProcessarGerencial` (`gerencial.prg:388-2324`), chamada por
`GerencialMes`/`GerencialDia` a partir de `Function Main(cTipo)` (`gerencial.prg:23-84`), que é o
ponto de entrada do job batch `gerencial.prg`. O parâmetro `cTipo` decide o modo de execução:
`"0"` = gerencial mensal completo, `"1"`/`"2"` = gerencial diário (cron), `"3"` = limpeza de
histórico de precificação, `"4"` = "gerar um gerencial em D-1 para liberar o basevendas"
(comentário literal, `gerencial.prg:62`). **Fonte:** `gerencial.prg:23-85`.

### Regra de recorte por tipo de documento

`Gera_VMBase_FrSaid` só processa notas de saída cujo `stipdoc` seja `VM`, `VF`, `N1`, `W3`, `MF`,
ou `OM` (esta última somente a partir de uma data de corte `_dtCortePca` parametrizada em
`GANREGUA`): `at(stipdoc,"VM VF N1 W3 MF")>0 .or. (stipdoc="OM" .and. sdtdoc >= _dtCortePca)`
(`gerencial.prg:3078`). Itens cujo produto começa com um prefixo listado no parâmetro `_servicos`
(régua de códigos de serviço) são excluídos desta função — eles são tratados separadamente por
`Gera_VMBase_Servico`. Notas do tipo `"XF"` são explicitamente comentadas como excluídas (trecho
comentado, mas a condição ativa já as exclui por omissão da lista). Notas com item SKU
`REFAT` em `FRSCOMP` são puladas integralmente ("Não exportar nota se o sku for REFAT",
`gerencial.prg:3064-3068`). **Fonte:** `gerencial.prg:3064-3080`.

### Cancelamento de nota e o flag `novocanc`

Quando a nota de saída está cancelada (`frsaid->scanc`), a rotina verifica se o cancelamento é
"novo cancelamento" (relacionado ao módulo de Trocas e Devoluções) chamando
`verifica_novocancelamento(...)` (`gerencial.prg:3112`, implementada em `gerencial.prg:7170-7185`).
Essa função consulta a tabela `FTROCAS` — `SELECT ... FROM ftrocas WHERE remp=? and rfil=? and
rped=? and rtab=? and rnfori=? and rflag='F'` — e retorna verdadeiro se algum registro tiver
`rnovocanc = .T.`.

- Se **for** "novo cancelamento": os registros de `VMBASE` daquele NF **não são apagados**, apenas
  recebem `novocanc := .T.` (`gerencial.prg:3223-3225, 3274-3278`). Isso preserva o histórico de
  venda para fins de apuração/auditoria mesmo quando a nota foi tecnicamente cancelada via o novo
  fluxo de trocas.
- Se **não for**: os registros de `VMBASE` correspondentes são copiados para uma tabela de log
  `VMCANC` (mesma estrutura de campos) e então **fisicamente apagados** de `VMBASE`
  (`gerencial.prg:3253-3283`).

Isso implica que `VMOBJ`/`BLMETAS` (que somam `VMBASE`) **não contam vendas de notas canceladas
pelo fluxo antigo**, mas **podem continuar contando** vendas de notas cuja "novo cancelamento" foi
sinalizado — um comportamento de negócio que precisa ser confirmado com o time de Trocas, pois é
uma diferença de tratamento não óbvia. **[INFERÊNCIA]** O objetivo aparente é que, no fluxo de
troca/devolução "novo", a baixa de comissão/meta é tratada por uma rotina complementar (fora do
escopo lido) em vez de por exclusão simples do VMBASE. **Fonte:** `gerencial.prg:3109-3283,
7170-7185`.

### Fórmula de margem (MB2) — inclui cashback, não documentado anteriormente

A fórmula de `bmb2` já estava registrada no data-model (Fase 1) como
`bvrnf-bvrimp-bjur+benc_cp+brebate-bcrep-bcomisr-bftembut`, mas a leitura da função real
`CalcMargemVMBASE` (`ganlib5.prg:52447-52469`), usada por todas as três rotinas de geração de
VMBASE (chamada em `gerencial.prg:4101-4102, 4233-4234, 4817-4818, 5459-5460, 5627-5628,
6392, 6430, 6975-6978`), mostra que a fórmula **também inclui o cashback (projeto GIVEX)**:

```
MB2 = bvrnf - bvrimp - bjur + benc_cp + brebate - bcrep(_avp) - bcomisr - bftembut
      - bcb_ganho + bcb_usado
```

Ou seja: cashback **ganho** pelo cliente na compra **reduz** a margem (é tratado como custo de
marketing/incentivo); cashback **usado** pelo cliente para pagar **é somado de volta** à margem
(o valor já foi descontado de `bvrnf`, então a soma restaura a margem "cheia" — presumivelmente
porque a Fast Shop é ressarcida pelo operador do programa de cashback). A função também tem uma
variante `bmb2_s`/parâmetro `lSangria` que troca `bcrep` por `bcrep_s` — **[INFERÊNCIA]** uma
variante de custo de reposição usada em contexto de "sangria" de caixa, sem confirmação adicional
no código lido. A função também expõe uma forma SQL equivalente (`lSQL=.T.`) usada em updates em
massa via Oracle. **Fonte:** `ganlib5.prg:52447-52469` (função lida integralmente), campo
`bcb_ganho`/`bcb_usado` documentados no data-model Fase 1 como "Cashback ganho/usado (GIVEX)".

### Fórmula de comissão do vendedor

A comissão (`bcomis`) é calculada em duas etapas, repetidas de forma idêntica em três pontos de
`Gera_VMBase_FrSaid` (`gerencial.prg:4072-4073, 4218-4219, 4789, 4794`):

```
bcomis = (v2 * (btab=="LC" ? 0.7 : dcomis_c) / 100) + (ValorSemEncargos(...) * dcomis_v / 100)
bcomis = if(bcod=="99_BONUS/DESC." .or. btx_desc>99, 0,
             if(bcomis>0, bcomis, ((scomis_c+scomis_v)/ValorSemEncargos(smerc,senc_cp,sdtdoc)) * v2))
```

Regras de negócio embutidas:
- Itens com código `"99_BONUS/DESC."` (bônus/desconto) **nunca geram comissão** (zerada
  explicitamente).
- Itens com `btx_desc > 99` (taxa de desconto acima de 99%, exceto quando a transação é do tipo
  `BRINDE` — ver seção seguinte) **também não geram comissão**.
- Se o percentual de comissão do item (`dcomis_c`/`dcomis_v`, vindos de `fcped_cp`) resultar em
  valor ≤ 0, a rotina faz um **rateio proporcional**: distribui a comissão total da nota
  (`scomis_c + scomis_v`, de `FRSAID`) proporcionalmente ao valor do item (`v2`) dentro do valor
  total sem encargos da nota.
- Para a tabela de preço `"LC"` (venda casada/específica), o percentual de comissão sobre a parte
  "c" é fixado em **70% do normal** (`.7` fixo no código, não parametrizado).

**Salvaguarda contra comissão anômala na própria NF** (antes de processar os itens): se a
comissão total da nota de saída, calculada como `(scomis_v*100)/ValorSemEncargos(smerc, senc_cp,
sdtdoc)`, exceder **3,1%**, a rotina **força a comissão da nota para exatamente 1%**
(`scomis_v := ValorSemEncargos(...)*.01`) e grava a alteração de volta em `FRSAID`, exibindo a
mensagem de status `"Revisando Comissao NF: " + <número da nota>` (`gerencial.prg:3134-3148`).
Esta é uma regra de proteção contra erro de cálculo/lançamento na origem — precisa ser confirmada
com o time de negócio se o limite de corte (3,1%) e o valor de correção (1%) ainda são os corretos,
pois são valores fixos ("hardcoded") sem parametrização visível. **Fonte:**
`gerencial.prg:3134-3148, 4072-4073, 4218-4219, 4789-4794`.

### Custo de reposição — fallback quando não informado

Quando o custo de reposição (`bcrep`/`crep_ori`/`bcrep_avp`/`crepavpori`) vier zerado do cadastro
e o item **não** for `"99_BONUS/DESC."`, o sistema usa um fallback de **91% do valor líquido**
(`bvliq*.91`) como estimativa de custo (`gerencial.prg:4068-4071`). Para `bcreps`/`creps_ori`
(variante "de serviço" do custo de reposição), quando zerado e o item não é bônus nem tem
`btx_desc>99`, o fallback é **90% do valor líquido** (`bvliq*.9`, `gerencial.prg:4078-4081`). São
percentuais fixos no código — **[INFERÊNCIA]** provavelmente uma margem padrão assumida na
ausência de custo real, mas o racional de negócio exato (por que 91% vs 90%) não está documentado
no código e deveria ser confirmado. **Fonte:** `gerencial.prg:4068-4081`.

### Desconto e fixação de preço (`bfixar_g`, `bfixar_v`, `bdesconto`, `btx_desc`)

A tabela auxiliar `LOG_PED_FIXAR_PRECO` (fora do domínio VMBASE mas central a esta regra) grava,
por item de pedido, o valor mínimo de fixação de preço do **gerente** (`FIXARGER`) e do
**vendedor** (`FIXARVEND`), além dos flags `PROD_OURO`/`COMIS_OURO` (produto e comissão
"ouro" — ver próxima seção). A função `gravaFixareProdOuroVMBASE()` (`ganlib5.prg:36152-36181`)
copia esses valores para `VMBASE` após a gravação do item:

```
VMBASE->BFIXAR_G   := FIXARGER
VMBASE->BFIXAR_V   := FIXARVEND
VMBASE->BPRDOURO   := if(PROD_OURO, "S", "N")
VMBASE->BCOMISOURO := COMIS_OURO
VMBASE->BDESCONTO  := if(FIXARVEND > VMBASE->BVRNF, "S", "N")
```

O comentário do próprio autor no código confirma a regra: **"Se o valor do fixar do vendedor for
maior do que o valor praticado, houve desconto."** (`ganlib5.prg:36176`) — ou seja, `BDESCONTO`
não é "o item teve um cupom/percentual de desconto aplicado" no sentido comercial comum, mas sim
um indicador técnico de que **o preço efetivamente praticado ficou abaixo do piso de fixação de
preço do vendedor**, o que sinaliza uma venda "descontada" para fins de auditoria/comissionamento.

O percentual de desconto (`BTX_DESC`) só é gravado quando `BTX_DESC` está vazio e `BTX_AUTOR`
(autorização/autorizador do desconto) não está vazio, via `grava_BTX_DESC_VMBASE()`
(`ganlib5.prg:36184-36217`), com a fórmula:

```
BTX_DESC = truncar( (1 - (VLRVENDA / MIN(FIXARGER, FIXARVEND))) * 100, 5, 2 )
```

isto é, o percentual de desconto é calculado contra o **menor** dos dois pisos de fixação
(gerente ou vendedor) — comentário no código confirma: `// Vlr Venda / Fixar Gerente ou Vendedor
(o menor)` (`ganlib5.prg:36208`). Também há um limite/normalização: no bloco de `REPLACE` de
`Gera_VMBase_FrSaid`, `btx_desc` é forçado para `98` quando `btx_desc > 99` **e** a transação não
é do tipo `BRINDE` (`dcodtrans` não começa com `"BRINDE"`) (`gerencial.prg:4052, 4198`) —
**[INFERÊNCIA]** aparentemente um teto de sanidade para o percentual de desconto exibido/gravado,
exceto quando o item é um brinde (onde 100% de desconto é esperado e legítimo). **Fonte:**
`ganlib5.prg:36152-36217`, `gerencial.prg:4045-4052, 4191-4198`.

### Produto/comissão "ouro" e política de remuneração completa

Além do flag simples `BPRDOURO`/`BCOMISOURO` copiado do `LOG_PED_FIXAR_PRECO`, existe um motor
bem mais completo de **política de remuneração** em `AnalisaPoliticaRemuneracao(cCertificado)`
(`ganlib5.prg:36222-36622`, chamada a partir de `FRSAID`/certificado de serviço), que:

1. Só considera aplicar uma política de remuneração adicional se **todos** os produtos vendidos na
   nota tiverem sido vendidos por valor igual ou acima do "fixar do Gerente" (com uma exceção de
   tolerância para o programa **"Fixar Prime"** — ver abaixo). Caso contrário, `GravaPolitica :=
   .f.` e nenhuma política é aplicada (`ganlib5.prg:36357-36370`).
2. Regra especial **"Fixar Prime"**: a partir da data parametrizada em `_DT_FIXARPRIME`, se o
   parâmetro `_FIXAR_TOLERANCIA` contiver `"TRUE"`, o valor de venda + encargos pode ficar
   **abaixo** do fixar em até uma tolerância monetária configurada em `_VAL_TOLERANCIA` e ainda
   assim ser considerado "fixado" (`lFixarPrime`) — código: `hLogPed["VLRVENDA"]+
   hLogPed["VLRENCARGOS"] >= hLogPed["FIXARPRIME"] - val(alltrim(regua('_VAL_TOLERANCIA')))`
   (`ganlib5.prg:36345-36354`). Antes dessa data de corte, a regra exigia igualdade exata
   (`VLRVENDA == FIXARPRIME`).
3. Para pedidos originados do canal VTEX (`lIsPedVTEX`, checado via `PedidoVTEX(...)`), o valor de
   venda comparado ao fixar inclui os encargos (`VLRVENDA+VLRENCARGOS`), porque — comentário do
   autor — **"os valores do fixar enviados pelo app vendedor novo possuem encargos embutidos"**
   (`ganlib5.prg:36358`).
4. Serviços do tipo `GX`/`G2`/`G3`/`GS`/`GQ` (garantia/seguro — códigos elegíveis "têm
   elegibilidade de um SKU no próprio código", comentário `ganlib5.prg:36393-36397`) são
   atribuídos ao produto vinculado (`FRSERV->GCODP`); demais serviços (instalação `GI`, suporte
   digital `GY`, entrega `GB`, POSA `GK`) incidem sobre o **produto de menor valor** da nota
   (excluindo chips, `!ProdutoEhChip`).
5. A política de remuneração aplicada (`cPoliticaAplicada`) é escolhida por uma **matriz de
   combinações** lida da tabela `PERC_POLITICA_REMUNERACAO`, com 12 percentuais distintos
   conforme a combinação de (a) fixado pelo vendedor ou pelo gerente, e (b) quantidade de
   serviços/acessórios anexados à nota (1 serviço, 2+ serviços, 1 acessório, 2+ acessórios,
   serviço+acessório) — chaves documentadas literalmente no comentário do código:
   `FIX_V_S, FIX_V_A, FIX_V_2S, FIX_V_2A, FIX_V_SA_S, FIX_V_SA_A` (fixado por vendedor) e o
   equivalente `FIX_G_*` (fixado por gerente) (`ganlib5.prg:36526-36539`). Se nenhuma dessas
   políticas se aplicar mas o produto tiver `COMIS_OURO > 0`, a política aplicada vira `"OURO"`
   (ou `"POSA"` se for um item POSA) (`ganlib5.prg:36578-36585`).
6. Ao final, `calculaComissaoGerente(...)` (`ganlib5.prg:36625+`) calcula a comissão adicional
   para **gerentes habilitados**, filtrando por cargo (`regua("_COD_COMISS_GER")`) e por gerentes
   ativos vinculados à tabela/loja (`sganger->gativo=1`). Um comentário datado de
   `23/02/2026` (`DMND0002130 - NOVA COMISSAO`) indica que esta é uma área **em mudança ativa**
   no momento da leitura: quando `LOG_PED_FIXAR_PRECO.NOVA_COMISSAO='S'`, a rotina toma um atalho
   e grava `ADC_OURO = (VLRVENDA*QTD)*(COMIS_OURO/100)` diretamente, sem passar pela matriz de
   políticas (`ganlib5.prg:36276-36308`). **Ponto de atenção para reescrita:** esta é claramente
   uma regra em transição — vale confirmar com o time de negócio qual das duas lógicas
   (matriz de políticas vs. "nova comissão") deve ser considerada a fonte de verdade atual antes
   de portar para Java. **Fonte:** `ganlib5.prg:36219-36680` (lido quase integralmente).

### Benefício de plano "Fast Prime"

`gravaFlagBeneficioFastPrime()` (`ganlib5.prg:38475-38488`) copia para `VMBASE` os campos
`BAXBENEF`/`BAXPLANO` a partir de `FCPED_AT->CAXBENEF`/`CPLNBENEF`, **somente quando**
`FCPED_AT->CAXBENEF == "S"` (pedido com benefício) e o cliente do pedido (`fcped_at->ccodcli`)
bate com o cliente da venda (`vmbase->bcli`). **Fonte:** `ganlib5.prg:38475-38488`.

### Origem da venda / canais especiais

- `OrigemVenda(...)` (`gerencial.prg:7159-7167`) retorna `"EL"` (venda eletrônica/e-commerce,
  inferido) quando `IsPed30min(...)` indicar que o pedido foi processado em até 30 minutos e a
  tabela de origem não for já `"EL"`; caso contrário, mantém a tabela de origem informada ou usa a
  tabela de venda (`cTab`) como fallback.
- Um requisito recente (`DMND0002177`, 19/06/2026) adiciona `BCANAL_FBA` a `VMBASE`, marcado com
  `"A"` quando `NotaFba(...)` identifica a nota como venda **FBA** (Fulfillment by
  Amazon/marketplace — inferido pelo nome) (`gerencial.prg:3288-3292, 4126`). É uma mudança bem
  recente e sinaliza que o VMBASE está sendo estendido para segmentar canal de venda além do
  próprio PDV/loja.

---

## VMOBJ — Objetivo x Realizado (base para meta de comissão)

### Papel e ciclo de geração

`VMOBJ` é o acumulador mensal de "objetivo vs. realizado" por empresa/tipo/mês/tabela/linha,
gerado pela rotina batch `ger_vmobj.prg` (arquivo lido por inteiro). O fluxo em
`Function main()` (`ger_vmobj.prg:3-277`):

1. Determina o "período do mês em curso" (`dt` = primeiro dia do mês corrente até `dt1` =
   `dtproc`, a data de processamento) e chama `AnalisaVMOBJ(...)` para o **mês corrente**.
2. Retrocede um mês (`--n1`, ajustando ano se necessário) e chama `AnalisaVMOBJ(...)` novamente
   para o **mês anterior** — ou seja, cada execução sempre recalcula **dois meses**: o corrente e
   o imediatamente anterior. Comentário do autor no topo do arquivo explica o motivo:
   *"dtproc = data para processamento use sempre o ULTIMO DIA DO MES p/ validar o dt1 como
   delimitador do mes em reprocesso... caso reprocesse com outra data va' na linha dt=dtproc-1
   da campanha de natal e altere para dt=dtproc"* (`ger_vmobj.prg:42-46`) — indício de um ajuste
   sazonal manual histórico ("campanha de natal") que o operador tinha que lembrar de fazer à mão.
3. `AnalisaVMOBJ(dt, dt1, n1, n2, nfir, mesano, LOBJPACK)` (`ger_vmobj.prg:278-372`), para cada um
   dos tipos `"L"` (loja) e `"C"` (corporativo):
   - **Zera** `jreal`/`jrealmg`/`jrealmgsem` de todos os registros existentes do mês/tipo.
   - **Apaga** os registros que ficaram com `jobj==0` (sem meta cadastrada) — não faz sentido
     manter um acumulador de realizado sem objetivo associado.
   - Varre `VMBASE` do período e, para cada linha, decide o tipo (`"C"` corporativo ou `"L"`
     loja) e a "tabela" (`xtab`) a usar:
     - Se `xtab` (calculado a partir de `btab`, com tratamento especial para a tabela `"LC"` que
       usa os 2 primeiros caracteres de `bclasse`) estiver na lista
       `"_62_63_65_68_71_72_74_78_92_58_PS_AE_"`, o tipo é `"C"` (corporativo).
     - Senão, se `btab` estiver entre as lojas cadastradas (`Fcadtab->tneg=="LJ"`) e a linha do
       produto **não** for `"YY"` (linha genérica de serviço não identificado), o tipo é `"L"`
       (loja).
     - Um `xtab < "53"` é forçado para `"01"` — **[INFERÊNCIA]** normalização de tabelas antigas
       fora do intervalo de códigos correntes de loja.
   - Soma no `VMOBJ` correspondente: `jreal += bvrnf`, `jrealmg += bmb2`,
     `jrealmgsem += bmb2 - (breter/100)*bvrnf` (esta última é a margem "sem retenção" — subtrai
     do MB2 já acumulado o valor de retenção aplicado sobre o valor de venda, dobrando o efeito da
     retenção; **[INFERÊNCIA]** parece intencional para reportar uma margem "líquida de retenção
     duplicada" mas o racional exato não está documentado).
4. Após varrer todo o período, recalcula `jating` (percentual de atingimento) para **todos** os
   registros do tipo `"C"` do mês: `jating := truncar(if(jobj>0, jreal*100/jobj, 0), 6)`. Quando a
   tabela está migrada para Oracle, o mesmo cálculo é feito via `UPDATE` SQL, com uma faixa de
   sanidade adicional: se `ROUND(jreal*100/jobj,2)` não estiver entre **-999,99 e 999,99**, o
   percentual é gravado como **0** em vez do valor calculado (`ger_vmobj.prg:82-91`) —
   salvaguarda contra overflow/outlier no percentual de atingimento.
5. Zera `jreal` para os meses **futuros** já cadastrados dos tipos `"G"` (garantia), `"I"`
   (instalação) e `"E"` (algum outro indicador — **[INFERÊNCIA]** possivelmente "entrega" ou
   "extensão", não confirmado) — antes de repopular olhando `VMBASE` mês a mês até o mês corrente
   (`ger_vmobj.prg:108-221`). Para cada mês, filtra os itens de `VMBASE` por tabela válida
   (`at(btab,lojas)>0`) e **não-serviço** (`at(left(bcod,2),_servicos)==0`), então:
   - Se o produto (2 primeiros caracteres do código) está na régua `_garantia`: acumula em
     `VMOBJ` tipo `"G"`, linha fixa `"GX"`.
   - Se começa com `"GI"` mas não é `"GICOMBATE"` e não está numa lista de exceções
     (`"GI.AT.SAC GI.ATEND.EMERG GINSTLGRHTS100 GINSTLGRHTS200"`): acumula em tipo `"I"`, linha
     fixa `"GI"`.
   - Se começa com `"GP"`: acumula em tipo `"E"`, linha fixa `"GP"`.
   Em todos os casos o valor acumulado é a **quantidade** (`bqte`), não o valor monetário — estes
   três tipos parecem ser contadores de unidades vendidas de garantia/instalação/outro, não metas
   de faturamento.
6. Por fim, revisa o cadastro `RHVEND` (vendedores) a partir dos últimos 90 dias de `VMBASE`:
   para cada vendedor (`bvend`) sem registro em `RHVEND`, cria um com nível `"G2"`, usuário
   `"SISTEMA"` e a linha/filial da última venda encontrada; se já existir mas com filial/linha
   vazia, preenche com os dados observados em `VMBASE` (`ger_vmobj.prg:224-272`) —
   **auto-cadastro de vendedor no boletim a partir do histórico de vendas**, sem intervenção
   manual.

**Fonte:** `ger_vmobj.prg:1-372` (arquivo lido integralmente).

---

## CUPOM FISCAL (CUPON / CUPON_CP) — `manut_cupon.prg`

Ver aviso no topo do documento: isto **não é** um cupom de desconto promocional.

### Fluxo e workflow de status (`UREC`)

`manut_cupon.prg` é uma ferramenta de suporte/retentativa manual para regularizar cupons fiscais
emitidos no PDV cujo processo de transmissão/conferência ficou pendente. Acesso restrito: só
usuários cadastrados nas listas de réguas `_desenv`/`_suporte` podem rodar a rotina — mensagem
`"Acesso nao permitido!"` caso contrário (`manut_cupon.prg:42-45`).

Fluxo por cupom (identificado por Data + Filial + Número + IP do caixa, `manut_cupon.prg:90`):

1. Se `CUPON.UREC` estiver em `"I"` (incompleto) ou `"C"` (ver abaixo — na verdade o teste é
   `$"IC"` o que cobre ambos): pergunta ao operador `"Cupon com status de incompleto (I), colocar
   status gerando (G)?"` — se sim, força `UREC := "G"` (`manut_cupon.prg:97-105`). *(Nota: a
   mensagem de confirmação só menciona o status "I", mas a condição testada também inclui "C" —
   possível imprecisão do texto da mensagem em relação à condição real, vale confirmar.)*
2. Filiais com **PAF** (outro modelo de emissão fiscal) são bloqueadas explicitamente desta
   rotina: `"Para filiais com PAF nao e' permitido utilizar esta rotina."`
   (`manut_cupon.prg:79-82`), checado via `SetaFilialPAF(cFilial)`.
3. Se `UREC == "G"` (gerando/pendente de captura do arquivo `.ret` da impressora fiscal): monta um
   array de pré-validação do client ECF-NET (`ECFNET_*`, de `ecf.ch`) cobrindo fabricação, versão
   do client, redução Z automática, flags fiscais, versão de firmware, datas de MF, troca de
   aplicativo (COO/CRO/VGT), número do caixa, versão de DLL e estado da impressora — todos
   marcados como obrigatórios (`.t.`). Se `PreValidaClient(...)` aprovar, chama
   `VerCupom_ECF_NET(...)` para efetivamente processar/conferir o cupom (`manut_cupon.prg:108-129`).
4. Se `UREC == "C"` (conferido/completo, pendente apenas do relatório gerencial): verifica se já
   existe registro em `FRELGERECF` para aquela combinação de data/empresa/filial/pedido/tabela; se
   não existir, tenta localizar o arquivo `rg-c*<emp><filial><ip><cupom>.ret` no diretório FTP
   local; se ausente, busca via `TRP20FTPGet(...)` no IP do caixa de origem
   (`RetIpEnvio(filial, ip)`); se ainda assim não encontrar, mostra
   `"Arquivo nao encontrado !!!^" + <caminho>`. Encontrando o arquivo, chama
   `VerCupom_ECF_NET(...)` no modo "R" (reprocessamento, inferido) (`manut_cupon.prg:133-178`).
5. Mensagens finais literais (`manut_cupon.prg:180-188`):
   - Sucesso: `"Cupom " + <número> + " com processo completo.^Caso tenha necessidade de emissao
     de VN, proceder no GAN^em EMISSAO NOTAS FISCAIS OUTRAS SAIDAS/ENTRADAS !!!"`
   - Cupom não localizado: `"Cupon " + <número> + " nao encontrado !!!"`
   - Sem status: `"Cupom " + <número> + " sem UREC !!!"`
   - Status não tratado: `"Cupom " + <número> + " com UREC " + <status> + " !!!^Processo nao
     executado."`

**Interpretação de negócio:** `UREC` funciona como uma máquina de estados do ciclo de vida do
cupom fiscal — `I` (incompleto) → `G` (gerando, aguardando captura do arquivo de retorno da
impressora fiscal) → `C` (conferido, aguardando relatório gerencial) → processo completo. A
rotina existe para destravar cupons presos em qualquer um desses estados por falha de comunicação
com o caixa/impressora fiscal. **Fonte:** `manut_cupon.prg:1-193` (arquivo lido integralmente).

---

## Metas e Indicadores (BLMETAS / BLMETADIST / BLCADIND / BLBOLETIM)

Nenhum dos arquivos originalmente listados no escopo (`ger_vmobj.prg`, `manut_cupon.prg`,
`blockpack.prg`, `gerencial.prg`, `acc_extrai_pedvf.prg`, `extrai_vf.prg`, `loja.prg`) contém o
motor de metas/indicadores por vendedor — ele vive inteiramente em `ganlib3.prg`, localizado via
grep de `FUNCTION` por `meta|indic|blmet` como instruído. As funções `Bl_*` (prefixo "Boletim")
formam um motor coeso e foram lidas quase por completo (`ganlib3.prg:59157-60912`,
`63371-63384`).

### Cadastro da meta agregada e cascata de distribuição

`BLMETAS` guarda a meta agregada por indicador/sub-indicador(linha)/ano/mês/tabela(loja) — já
documentado na Fase 1. A leitura de `Bl_DistribuiMetasPorLinha(lAutomatico, nMes, nAno,
aEmailDistr, cTabela)` (`ganlib3.prg:59157-59389`) confirma o mecanismo de cascata:

1. Soma a meta de faturamento cadastrada em `BLMETAS` para o indicador fixo **`"0010"`**
   (código hardcoded — **confirmado como o indicador de "Faturamento"**, ver adiante) por
   tabela/loja.
2. Compara com a soma já distribuída em `BLMETADIST` (tipo `"L"` = distribuição por linha) para a
   mesma tabela.
3. **Se os totais divergirem** (a meta cadastrada mudou desde a última distribuição): apaga as
   linhas de `BLMETADIST` que sobraram sem correspondência exata, e para cada uma delas chama
   `Bl_Email_AddUsuario(...)` para acumular uma lista de usuários a notificar, e em seguida apaga
   **todas** as distribuições por vendedor (`BLMETADIST` tipo `"V"`) daquela linha/tabela/mês —
   forçando o recálculo completo na próxima chamada de `Bl_DistribuiMetasPorVendedor`.
4. Ao final, `Bl_Email_EnviaUsuario(aEmailDistr)` (`ganlib3.prg:59445-59474`) envia e-mail/netmail
   aos gestores cujas metas distribuídas foram descartadas, com o assunto literal
   **"METAS AJUSTADAS FORAM RECALCULADAS"** e corpo: *"Atencao, ... As metas pre-definidas para a
   tabela <tabela> linha <linha> foram recalculadas, pois foi identificada alteracao no valor
   total da meta."*

Ou seja: **alterar a meta agregada em `BLMETAS` invalida em cascata toda a distribuição
individual já feita**, obrigando reprocessamento e notificando os gestores — uma regra de
integridade importante para a reescrita (não é "meta muda e pronto": há efeito cascata com
auditoria por e-mail). **Fonte:** `ganlib3.prg:59157-59474`.

### Distribuição por vendedor — fórmula exata (dias trabalhados)

`Bl_DistribuiMetasPorVendedor(lAutomatico, aEmailDistr)` (`ganlib3.prg:59500-59673`), que deve
estar com o cursor posicionado no registro de `BLMETAS`, confirma e detalha exatamente a regra já
inferida na Fase 1 ("distribuição proporcional a dias trabalhados"):

```
nDias    = soma dos dias trabalhados de todos os vendedores da tabela/linha/mês (via BLBOLETIM)
nMetaDia = meta_da_linha / nDias
meta_do_vendedor[i] = round(dias_trabalhados[i] * nMetaDia, 2)
```

A meta de referência (`nMeta`) é a distribuição por **linha** já gravada em `BLMETADIST` (tipo
`"L"`), com fallback para o valor bruto de `BLMETAS.meta` se ainda não houver distribuição por
linha. A rotina também detecta se a distribuição por vendedor precisa ser recalculada
(`lRecalculaMeta`) em três situações: (a) os dias trabalhados de algum vendedor mudaram desde a
última distribuição gravada; (b) o total distribuído por vendedor não bate com o total calculado
agora; (c) algum vendedor cadastrado no boletim atual não foi encontrado na distribuição anterior
(vendedor novo). No modo automático, a meta calculada é gravada diretamente em `BLBOLETIM.meta`
(e `metamin` é sempre zerado nesse recálculo). **Fonte:** `ganlib3.prg:59500-59673`.

`Bl_DistribuiMetasServicos(...)` (`ganlib3.prg:59703+`) aplica lógica análoga para metas de
serviço (indicador informado por parâmetro em vez de fixo `"0010"`), não lida em detalhe por
redundância estrutural com a função de linha.

### Apuração do realizado — motor genérico sobre VMBASE

`Bl_ApurarNoVmBase(nEmpresa, nAno, nMes, nDia, cVendedor, lRetornaId, aFuncApura, cIndicador,
cLinha)` (`ganlib3.prg:60605-60715`) é o motor genérico de apuração usado por todos os
indicadores. Características centrais:

- Se `cVendedor` vier vazio, apura **todos** os vendedores cadastrados no boletim do
  tipo `"01"` daquele ano/mês (`BLBOLETIM`).
- Parâmetro `nDia`: quando diferente de zero, **restringe a apuração até aquele dia do mês**
  (`Day(bdt) <= nDia`) — usado para simular/recalcular o "boletim parcial" de metas no meio do
  mês, sem esperar o fechamento.
- Usa a chave calculada por `Bl_ChaveVmBase(lLinha, nEmpresa, cVendedor, nAno, nMes, cLinha)`
  (`ganlib3.prg:60717-60724`) — monta `empresa+vendedor+ano+mês(+linha)` — para posicionar em
  `VMBASE` na ordem 5 (`Str(bemp,1)+bvend+...`, ordem não detalhada na Fase 1 mas usada aqui);
  `Bl_CondicaoVmBase(lLinha, cChave, nDia)` (`ganlib3.prg:60726-60733`) é o predicado de
  continuação do laço, cruzando chave + corte de dia.
- Para cada linha de `VMBASE` com vendedor preenchido, executa uma ou mais **funções de filtro**
  passadas em `aFuncApura` (via `Hb_Exec`, chamada de função por ponteiro/codeblock) —
  cada indicador tem sua própria função de filtro:
  - `Bl_FiltroApuracaoFaturamento` (`ganlib3.prg:60757-60779`): soma `vmbase->bvrnf` por
    indicador/linha/vendedor, para **todos** os indicadores retornados por
    `Bl_ObterIndicadores(...)` (ver adiante).
  - `Bl_FiltroApuracaoMargem` (`ganlib3.prg:60595-60603`, corpo em `Bl_FiltroApuracaoMargem`):
    apura por margem em vez de faturamento (fórmula do filtro específico não lida em detalhe, mas
    reusa a mesma infraestrutura).
  - `Bl_FiltroApuracaoServicos` (`ganlib3.prg:60781+`): soma por sub-indicador de serviço, cruzando
    a linha do produto vinculado ao serviço.
  - `Bl_FiltroApuracaoPosPago` (`ganlib3.prg:60735-60755`): conta (não soma valor — conta
    ocorrências) vendas cujo pedido está marcado como "pós-pago no plano" (`fcped_cel->lprepos ==
    "O"`), com `bqte > 0`. Este indicador tem código fixo
    `_BL_CODIGO_INDICADOR_POSPAGO` (constante de `.ch`, valor exato não confirmado no código
    lido).
  - Um parâmetro `lMesmaNota` evita contar duas vezes indicadores derivados da mesma nota fiscal
    quando há múltiplos itens (`hTmpSkipNotas`, chave por empresa+data+tabela+NF+série).
- Retorna um `Hash` aninhado `indicador → linha → vendedor → valor acumulado` (ou, se
  `lRetornaId=.T.`, um array com os `RecNo()` de VMBASE que contribuíram, útil para navegação/
  drill-down em tela).

**Fonte:** `ganlib3.prg:60585-60807` (funções de apuração e filtro lidas integralmente).

### De onde vêm os indicadores por linha (`BLINDSRV`/`BLCADIND`)

`Bl_ObterIndicadores(aIndicadores, cLinha)` (`ganlib3.prg:60849-60879`) decide **quais**
indicadores um item de `VMBASE` alimenta:

- Se a linha do item (`vmbase->blinha`) estiver na lista de linhas de serviço
  (`Bl_ObterLinhasServico()`), busca em `BLINDSRV` (por linha) **todos** os códigos de indicador
  vinculados àquela linha de serviço — um mesmo item de serviço pode alimentar **múltiplos**
  indicadores simultaneamente. Casos especiais: se o item de serviço não tem vínculo com produto
  (`bped==9999999 .and. bnf==999999`), usa linha fixa `"99"` (padded para 6); caso contrário,
  procura o produto vinculado via `FRSERV->GCODP` (por certificado, `vmbase->bcert`) e usa a
  **linha do produto vinculado**, não a linha do próprio serviço.
- Senão (produto normal, não-serviço): o único indicador é o fixo
  `_BL_CODIGO_INDICADOR_FATURAMENTO` — **confirmando que o código `"0010"` usado como literal em
  `Bl_DistribuiMetasPorLinha` é de fato o indicador de Faturamento**.

`Bl_IndicadoresDeServico()` (`ganlib3.prg:60881-60910`) simplesmente lista todos os códigos de
`BLCADIND` cuja flag `servico` é verdadeira — e a forma como é testada no código
(`If blcadind->servico`, usado diretamente como condição lógica, não como comparação de string)
sugere fortemente que **`BLCADIND.servico` é um campo lógico/boolean real**, não um char "S"/"N"
como a Fase 1 havia inferido por precaução — vale ajustar essa inferência no modelo de dados.
**Fonte:** `ganlib3.prg:60849-60910`.

### Nota/grade de atingimento (escala 0–10)

`BL_CAL_REGRA3(nMeta, nReal)` (`ganlib3.prg:63371-63384`) calcula uma **nota em escala 0 a 10**
(não confundir com o percentual de atingimento `jating` de `VMOBJ`, que é 0–999,99%):

```
nota = 10 * realizado / meta
nota = min(nota, 10)   // nunca ultrapassa 10
nota = max(nota, 0)    // nunca fica negativa
nota = round(nota, 2)
```

**[INFERÊNCIA]** Pelo nome da função (`REGRA3`) e pelo contexto (biblioteca de boletim), esta é
provavelmente uma de **múltiplas regras de conversão meta→nota** usadas na composição de um
"boletim" agregado por vendedor (score final de performance) — não foi encontrada, no trecho
lido, a definição de `BL_CAL_REGRA1`/`BL_CAL_REGRA2` nem onde exatamente `BL_CAL_REGRA3` é
consumida; recomenda-se busca complementar antes de reimplementar o boletim completo. **Fonte:**
`ganlib3.prg:63371-63384`.

### Funções de diagnóstico do cálculo de meta

`Bl_VerEtapasCalculo`, `Bl_VerEtapasCalculoIndicador`, `Bl_VerEtapasCalculoSubIndicador`
(`ganlib3.prg:62724-62793, 62793-62894, 62894+`) existem como telas/rotinas de **auditoria do
próprio cálculo de meta** — permitindo ao usuário consultar, indicador por indicador e
sub-indicador por sub-indicador, como o valor de atingimento foi composto. Não foram lidas em
profundidade (fora do orçamento desta análise) mas sua existência confirma que o negócio já
reconhece a complexidade/opacidade do cálculo de metas o suficiente para precisar de uma tela
dedicada de "explique este número" — um sinal de que a reimplementação em Java deve preservar
rastreabilidade/auditabilidade equivalente, não apenas o resultado final. **Fonte:**
`ganlib3.prg:62724-62894` (nomes e localização confirmados, corpo não lido).

### Indicadores de devolução, cartão Fast, SAC, pós-pago

`Bl_ApuracaoIndicadorDevolucoes`, `Bl_ApuracaoIndicadorCartaoFast`, `Bl_ApuracaoIndicadorSAC`
(`ganlib3.prg:60115-60456`, não lidas em detalhe) existem como indicadores adicionais além de
Faturamento/Margem/Serviço/PósPago — confirmando que o "boletim" de metas do vendedor é
multidimensional (não só faturamento), incluindo qualidade de atendimento (SAC) e adesão a
produtos financeiros (Cartão Fast). Recomenda-se leitura complementar dessas três funções antes
de reimplementar o módulo de boletim completo, pois não foram cobertas em profundidade nesta
passada. **Fonte:** localização confirmada em `ganlib3.prg:60115-60585`, corpo não lido em
detalhe (fora do orçamento desta análise).

---

## Extração de VF/MF pendente (`acc_extrai_pedvf.prg`, `extrai_vf.prg`) — contexto, fora do núcleo

Como já registrado, estas duas rotinas **não tocam VMBASE/VMOBJ/CUPON/BLMETAS**. São incluídas
apenas como referência de contexto por terem sido apontadas no escopo original:

- `acc_extrai_pedvf.prg` (`Function acc_extrai_pedvf()`, arquivo lido integralmente): relatório
  interativo que lista pedidos de Venda Futura/Mercadoria Futura (`TLOJVF`/`TLOJVFCP`) cuja
  remessa ainda está pendente num intervalo de datas informado pelo operador, cruzando com
  `FRSAID`/`FRSDV`/`FCPED_CP` para detectar remessa parcial, devolução da remessa sem
  devolução da VF (status `"DEVOL.REMESSA SEM DF/MD"`) e pedido/NF não localizado. Gera CSV e
  envia por e-mail ao endereço informado (domínio fixo `@fastshop.com.br` concatenado ao usuário
  informado, `manut_cupon.prg`-like). Mensagem de sucesso: `"Extracao executada com exito"`.
- `extrai_vf.prg` (`Function extrai_vf()`, arquivo lido integralmente) é uma **versão V3, mais
  completa**, do mesmo relatório — soma valores de produto/frete/serviço/encargos da VF original,
  subtrai devoluções (totais ou parciais, via `ERENT`/`ERECOMP`/`FRSDV`) e subtrai remessas já
  emitidas (via `FCPED_CP`), produzindo o saldo líquido ainda pendente por pedido. Também gera CSV
  e envia por e-mail.

Ambas usam o padrão de alias espelhado `frsaid`/`afrsaid`, `frscomp`/`afrscomp`, etc. (tabela
"SERCON" — **[INFERÊNCIA]** possivelmente uma base de contingência/histórico paralela usada
quando o registro não é encontrado na tabela principal) para tolerar registros movidos para uma
área de histórico. **Fonte:** `acc_extrai_pedvf.prg:1-415`, `extrai_vf.prg:1-728`.

---

## Pontos que exigem validação humana antes de reimplementar em Java

1. **"Cupom de desconto"**: confirmar com o negócio se este conceito existe de fato em algum
   outro módulo fora do escopo lido (ex.: e-commerce/loja virtual), ou se o termo do enunciado da
   tarefa se referia mesmo ao cupom fiscal ECF (`CUPON`). Ver seção de aviso no topo.

2. **Comissão anômala forçada para 1%** (`gerencial.prg:3134-3148`): o limite de 3,1% e a
   correção fixa para 1% são valores "hardcoded" sem parametrização visível — confirmar se ainda
   fazem sentido ou se deveriam ser parametrizados/removidos na reescrita.

3. **`novocanc` e VMBASE não deletado em cancelamentos "novos"** (`gerencial.prg:3109-3283`):
   confirmar com o time de Trocas/Devoluções o efeito exato sobre metas e comissão quando uma nota
   é cancelada via o fluxo novo — os valores continuam contando para `VMOBJ`/`BLMETAS` enquanto
   `novocanc=.T.`?

4. **Matriz de política de remuneração vs. "NOVA_COMISSAO"** (`ganlib5.prg:36276-36308`):
   mudança de regra em curso (comentário datado de fevereiro/2026); definir com o negócio qual
   lógica é a vigente/definitiva antes de portar.

5. **Fallbacks de custo de reposição (91%/90% do valor líquido)** (`gerencial.prg:4068-4081`):
   confirmar o racional de negócio por trás desses percentuais fixos.

6. **`BL_CAL_REGRA3` e eventuais `BL_CAL_REGRA1`/`REGRA2`** (`ganlib3.prg:63371-63384`): a busca
   nesta análise não localizou as outras regras nem o ponto de consumo da nota 0–10; recomenda-se
   levantamento complementar antes de reimplementar o "boletim" agregado do vendedor.

7. **Indicadores de Devolução/Cartão Fast/SAC** (`ganlib3.prg:60115-60456`): não foram lidos em
   profundidade nesta passada (orçamento de tempo); a reescrita completa do módulo de metas
   precisará dessa leitura complementar.

8. **Significado exato de "Estoque LB"** em `blockpack.prg` e o campo `"E"` (tipo `VMOBJ`
   distinto de `"G"`/`"I"`) em `ger_vmobj.prg:139-145`: nomes/siglas sem expansão no código lido.
