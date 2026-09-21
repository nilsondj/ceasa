# Fase 2 — Regras de Negócio: Núcleo do Fluxo de Trocas/Devoluções/Cancelamentos

> Reconstrução funcional do coração do módulo de pós-venda do GAN, a partir da leitura direta do
> corpo das funções (não apenas grep de campos) em `trocas.prg` (21.827 linhas), `cancela_orm.prg`
> (877 linhas, lido na íntegra) e `acc_liberaorm.prg` (131 linhas, lido na íntegra). Cobre o mesmo
> domínio já mapeado em dados na Fase 1
> ([data-model/03-trocas-devolucoes-garantias.md](../data-model/03-trocas-devolucoes-garantias.md)).
>
> **Método**: `grep -nE "^(STATIC )?(FUNCTION|PROCEDURE) "` (case-insensitive) para listar as ~70
> rotinas de `trocas.prg`; leitura integral, por trechos com offset/limit, da função `MAIN`
> (`trocas.prg:13772-18895`, ~5.100 linhas) e de `AcaoProc` (`trocas.prg:3670-5298`, ~1.600 linhas —
> o dispatcher de edição de campos da ficha, onde vive a maior parte das regras de negócio
> "vivas"); leitura integral de `tr_regra_troca` (regras de prazo), `gera_orm`, `TR_Monta_troca`,
> `montaMov`, `entradaPJ`, `verif_s2`/`DigNFS2`, `inic_ficha`, `TR_LerArquivoColetor` e das demais
> funções pequenas do fim do arquivo. `prepara_nf` (6.048-9.911, ~3.860 linhas) e `DigNFS2`/`gEntradaTs`/
> `gTS_Entr` (majoritariamente máscaras de tela e cálculo fiscal linha-a-linha) foram cobertas por
> leitura direta das primeiras ~450 linhas de cada uma mais varredura de todas as mensagens
> `MyAlert`/`myalert`/`msg` do arquivo (que expõem a regra na própria interface) — não foram lidas
> letra por letra as ~3.400 linhas restantes de máscaras de tela/cálculo de impostos linha a linha,
> por serem repetição mecânica de layout de NF, sem regra de negócio nova.
> Toda regra cita `arquivo.prg:linha` ou nome de função. **[INFERÊNCIA]** marca dedução sem
> confirmação explícita no código.

---

## Visão geral do fluxo ponta a ponta

A "Ficha de Troca" (`FTROCAS`) é criada a partir de uma NF de venda original (`FRSAID`) e evolui
através dos seguintes estágios, todos manipulados dentro da função `MAIN` de `trocas.prg` (um único
programa de tela, estilo Clipper, com um grande "formulário" de campos editáveis chamado
"checklist"):

1. **Localização da NF de origem** — o operador informa NF/série/filial; `MAIN` posiciona `FRSAID`,
   verifica pendências (nota em trânsito, romaneio, cupom fiscal vinculado, serviços embutidos) e
   chama `inic_ficha()` (`trocas.prg:12843`) para montar a lista de itens elegíveis à devolução,
   calculando o saldo já devolvido anteriormente (via `FRSDV`/`ERENT`/`ERECOMP`) para não permitir
   devolver mais do que o saldo disponível.
2. **Criação/abertura da ficha** — `FTROCAS` é criada com `PegaID("TROCAS")` (`trocas.prg:15943`)
   ou reaberta se já existir para aquele pedido/NF.
3. **Preenchimento do "checklist"** — via `AcaoProc()` (`trocas.prg:3670`), o operador define, campo
   a campo: tipo de ficha (`RTIP`: T/C/D), subtipo (`RTIP_TROCA`, 1 a 10), motivo (`RMOTIVO`) e
   ocorrência (`ROCOR`), avaliação física do produto (lacre, embalagem, avaria, mau uso, defeito),
   itens/quantidades a devolver, e (se aplicável) endereço/transportadora de coleta.
4. **Consistência de regras de troca** — a cada alteração relevante do checklist, `tr_regra_troca()`
   (`trocas.prg:20347`) recalcula `RFLAG`, bloqueando (`"N"`) ou liberando o processo conforme prazos,
   tipo de produto, motivo e histórico da ficha.
5. **Aprovação** — se `RFLAG` ficar diferente de bloqueado e ainda não há assinatura (`RAPROV`
   vazio), o sistema exige autenticação de um usuário autorizado (gerente/SAC/master, conforme
   regras descritas na seção de alçada) para liberar a ficha (`RFLAG := "L"`).
6. **Geração de ORM e/ou movimentação** — se o subtipo é "com coleta" (`RTIP_TROCA` 3 ou 6), gera-se
   uma Ordem de Retirada de Mercadoria (`gera_orm`, `trocas.prg:1427`) e a ficha fica com
   `RFLAG := "C"` (aguardando retorno físico da coleta); caso contrário, chama-se `montaMov()`
   (`trocas.prg:5771`) que por sua vez chama `prepara_nf()` (`trocas.prg:6048`) para emitir a(s) NF(s)
   de devolução/entrada e marcar `RFLAG := "F"`.
7. **Retorno da coleta / conferência** — quando o produto retorna fisicamente (coleta ou entrega em
   loja), a conferência é feita via arquivo do coletor de dados (`TR_LerArquivoColetor`,
   `trocas.prg:20739`) ou manualmente; a ficha muda de `"C"`/`"O"` para `"L"` e então é finalizada.
8. **Finalização** — `RPROC := .T.` e `RFLAG := "F"` (`trocas.prg:5948`, `9759`, `6205`), com envio de
   e-mails de notificação (Estoque, SAC, Financeiro) conforme o caso.
9. **Cancelamento da ORM/ficha** (fluxo alternativo, fora de `MAIN`) — `cancela_orm.prg` e
   `acc_liberaorm.prg`, descritos em seção própria.

Fonte: `trocas.prg:3670-5298` (AcaoProc), `trocas.prg:13772-18895` (MAIN), `trocas.prg:12843` (inic_ficha).

---

## Tipos de ficha (RTIP) e subtipos (RTIP_TROCA) — semântica funcional

A Fase 1 já documentou os valores (ver tabela em
[03-trocas-devolucoes-garantias.md](../data-model/03-trocas-devolucoes-garantias.md)); esta seção
acrescenta o comportamento real de cada subtipo, extraído do comentário de cabeçalho de `AcaoProc`
(`trocas.prg:3690-3701`) e das regras de habilitação (`trocas.prg:3818-4062`):

- **1 — Troca, NF não expedida**: só pode ser indicada para notas de CD Regional/CD (salvo
  transportadora própria Fast Shop) e, se o pedido ainda não tem remessa emitida (`VF`/`MF`/`N1`),
  **só** esta opção (ou a 4, cancelamento) pode ser escolhida (`trocas.prg:3816-3817`: "Devido a esta
  VF/MF/N1 nao possuir remessa emitida, so podera ser selecionado Troca/Devolucao - N.Fiscal Nao
  Expedida."). Bloqueada se a NF já tem romaneio (`trocas.prg:3826-3833`).
- **2 — Troca, com entrega do produto nesta unidade**: não pode ser indicada quando a filial de
  estoque é um CD; só pode ser lançada por usuário da mesma filial onde ocorre a entrada física do
  produto, e (regra geográfica) só pela filial do mesmo Estado da filial de origem
  (`trocas.prg:3834-3843`).
- **3 — Troca com coleta**: só permitida para notas emitidas por depósito/CD (salvo parametrização
  `_FIL_ENVIA_EST_SITE`); só pode ser indicada na mesma filial da nota (com exceção para CD 63/CD
  SP conforme `lGoLiveReg()`) (`trocas.prg:3870-3875`). Dispara a criação de uma ORM (ver seção
  própria).
- **4 — Cancelamento, NF não expedida**; **5 — Cancelamento, com entrega nesta unidade**;
  **6 — Cancelamento com coleta**: espelham as regras 1/2/3, mas para `RTIP="C"`
  (`trocas.prg:3922-3989`).
- **7 — Devolução no ato da entrega**: fluxo mais automatizado — ao ser selecionado, o sistema já
  grava `RAPRES_NF := "S"`, `RET_COMPL/RET_EMBAL/RET_CONF := "S"`, `RAPROV := "DEVOL.ATO"` e
  `RFLAG := "L"` automaticamente (aprovação implícita, sem exigir senha de gerente)
  (`trocas.prg:4036-4059`). Bloqueada se a NF ainda não tem romaneio e não é do tipo `W3`/tabela
  `LE` (`trocas.prg:4018-4024`).
- **8 — Devolução, troca de Nota Fiscal**: bloqueada por padrão
  (`myalert("Opcao TROCA DE NOTA FISCAL foi bloqueada !!")`, `trocas.prg:3815`) salvo quando o fluxo
  de envio ao estoque do site está habilitado (`cEnviaEstSite`).
- **9 — Troca de mercadoria não retirada pelo cliente** / **10 — Cancelamento idem**: só permitida
  para notas na modalidade "RETIRA" (`EhRetira`) e mesma filial da nota; adicionalmente,
  `tr_regra_troca()` exige que a NF seja **do mesmo dia** e proíbe troca parcial nesse subtipo
  (`trocas.prg:20466-20474`).

Fonte: `trocas.prg:3690-3701, 3816-3989, 4018-4059, 20466-20474`.

---

## Status da ficha (RFLAG) — semântica operacional

O comentário de cabeçalho de `AcaoProc` (`trocas.prg:3680-3688`) documenta o significado real,
mais rico do que a Fase 1 havia capturado:

| RFLAG | Significado funcional |
|---|---|
| `""` (branco) | Em processo — nenhuma pendência de cobrança/avaliação detectada ainda. |
| `P` | Em processo (uso residual, pouco observado). |
| `E` | Produto **sem embalagem** — cobrar no mínimo 10% de taxa administrativa. |
| `A` | Produto **aberto** (sem lacre) — cobrar no mínimo 10% (ajustável até 30% por usuário autorizado) de taxa administrativa. |
| `M` | Produto **lacrado, mas com mais de 45 dias** da entrega — cobrar os tributos (27,1% do valor total da NF, ver seção de cálculo de crédito). |
| `L` | Liberado para emissão de devolução/troca (aprovado). |
| `C` | Falta coleta — ORM gerada, aguardando retorno físico. |
| `O` | Aguardando conferência (de número de série, via coletor). |
| `F` | Já processada a troca/devolução e lançada no estoque (finalizada). |
| `N` | Não liberado (bloqueado por regra de negócio — motivo textual fica em `RFLAGDET`). |

`RFLAG` é recalculado por `tr_regra_troca()` a cada alteração relevante do checklist (motivo, tipo,
avaliação do produto) e só é sobrescrito para `"L"` mediante aprovação (ver seção de alçada) ou,
para o subtipo 7 (devolução no ato), automaticamente.

Fonte: `trocas.prg:3680-3688, 20347-20654`.

---

## Prazos e regras de elegibilidade (`tr_regra_troca`)

`tr_regra_troca()` (`trocas.prg:20347-20654`) é a função central de consistência — roda sempre que
motivo, tipo de troca ou avaliação do produto mudam, e é a que decide se `RFLAG` vira `"N"`
(bloqueado), `"M"/"A"/"E"` (libera com cobrança) ou vazio/`"L"` (livre). Todas as contagens de prazo
usam a variável `diasbase`, calculada em `MAIN` como:

```
diasbase := date() - (data de entrega efetiva ao cliente SDTEE, senão data de saída/expedição
                       SDTSAI, senão data de emissão da NF SDTDOC — o primeiro valor preenchido)
```
(Fonte: `trocas.prg:14602, 14891, 15883`.)

### Regras por tipo de produto/defeito (quando `rav_def=="S"` ou `rtf_def=="S"` ou `rocor=="A1"`, ou seja, alegação de defeito de fabricação, e a ficha ainda não tem aprovação)

- **Celular** (`TipoProd` contém "Celular"): troca de Nota Fiscal (`RTIP_TROCA=8`) só é permitida
  **no mesmo dia** da entrega; demais trocas por defeito de celular, até **7 dias**; se detectado
  indício de mau uso (`RTF_MUSO=="S"`) e a condição `LPe` for verdadeira **[INFERÊNCIA: `LPe`
  provavelmente indica "linha específica/produto elegível" — não confirmado no trecho lido]**,
  bloqueia mesmo dentro do prazo ("Celular no Prazo mas com mau uso").
- **Lista de casamento** (`llst`, sem avaria/mau uso/defeito e não é NF tipo `RU`): não há bloqueio
  por prazo aqui — em vez disso o `RFLAG` é definido como `"M"` se `diasbase>45`, ou `"A"` se o
  produto está sem lacre (exceto ocorrências A1/A6 e linha branca).
- **Produto HP/Compaq**: prazo do fabricante de **15 dias**; mau uso bloqueia mesmo dentro do
  prazo.
- **Demais casos** de defeito: mau uso bloqueia sempre; caso contrário, prazo de **7 dias**.

### Regras gerais por motivo/ocorrência (independente de defeito)

- Troca de Nota Fiscal de **celular** fora do dia da venda: bloqueada.
- **Avaria estética** de celular (`RTIP_TROCA=4`): só no mesmo dia.
- Devolução de celular por motivo diferente de `A1` (defeito), com `diasbase>7`: bloqueada.
- `diasbase>45` **e** (`ROCOR=="K9"` "Opção do Cliente" **ou** tabela `LC` — Lista de Casamento):
  bloqueado — "Lista de Casamento c/mais de 45 dias" / "Opcao do Cliente c/NF.Entrega acima de 45
  dias".
- `ROCOR=="M6"` (arrependimento) com `diasbase>7`: bloqueado — "Excedido Prazo 7 dias
  p/Arrependimento" (direito de arrependimento, art. 49 CDC, tem prazo de 7 dias corridos).
- `diasbase>15` e ocorrência em `{A1 (Defeito Funcional), E5 (Erro de Entrega), V1, B1-B4
  (Desacordo com Pedido)}` **ou** `RTIP_TROCA` de cancelamento com devolução de valor (4/5/6):
  bloqueado — "Excedido Prazo 15 dias p/...".
- **Cancelamento** (`RTIP=="C"`) só é permitido para `RMOTIVO==1` — qualquer outro motivo é
  bloqueado com a mensagem "Cancelamento permitido somente p/ motivo Arrepend.CDC Art. 49".
- Motivos "Erro de Entrega" (6), "Erro de Venda" (7), "Cliente mudou de opção" (2): **o cliente não
  pode ter usado o produto** — `RAV_USOU=="S"` bloqueia com "Cliente nao pode ter usado o produto".
- **Lista de Casamento**, opção na loja (`RTAB=="LC"`, `RTIP_TROCA` 2 ou 5, `RMOTIVO==2`): permitida
  até **30 dias**, e só para produtos retirados pelos próprios convidados (campo `CRETIRA` de
  `FCPED_AT` deve conter "RETIRA").
- **Lista de Casamento com coleta** (`RTIP_TROCA` 3 ou 6, `RMOTIVO==2`): sempre bloqueada — "Troca
  opcao c/ Coleta de LC nao permitida".
- Motivos {1 (CDC 49), 6, 7, 2, 38, 36} com `diasbase>7`: bloqueado — "Troca permitida somente ate
  7 dias".
- `RTIP_TROCA` 9 ou 10 (mercadoria não retirada pelo cliente): só permitido se a **NF é do mesmo
  dia** e **não é troca parcial** (`EhTrocaParcial()`, que verifica se algum item selecionado tem
  quantidade diferente do saldo disponível, `trocas.prg:20658-20669`).

### Regras específicas — Consórcio Banco do Brasil (`l_BB`, `VERNF_BB`)

`l_BB` é `.T.` quando a condição de pagamento da NF é `"BB"` ou é multi-pagamento (`"ZZ"`) contendo
`"BB"` em qualquer uma das 4 parcelas (`VERNF_BB`, `trocas.prg:3637-3666`). Se verdadeiro:

- Troca de NF (subtipo 8): só no mesmo dia da venda, e só se for modalidade retira ou NF ainda não
  expedida (`trocas.prg:20480-20498`).
- Cancelamento de NF retira já expedida (subtipo 4): só com aprovação do master
  ("Canc.NF.Retira Bco.Brasil, somente aprov.do master").
- Cancelamento com entrega nesta unidade (subtipo 5): **sempre bloqueado**.
- Cancelamento com coleta (subtipo 6): **sempre bloqueado**.

### Regras específicas — Celular com chip (`TR_TemChip`, subtipo `nftipo=="VM"`)

Quando o pedido tem celular com chip vinculado e a ficha ainda não tem aprovação
(`trocas.prg:20529-20607`):
- **Troca de NF** (8): só no mesmo dia; se há chip, é obrigatório selecionar chip **e** aparelho
  juntos.
- **NF não expedida** (1): se há chip, exige selecionar chip+aparelho juntos; chip **pós-pago**
  (`TR_PrePosChip(...)=="O"`) não pode ser devolvido por esta via.
- **Arrependimento** (`ROCOR=="M6"`): só permitido para tabelas de venda Internet/Corporativo
  (`92 71 74 78 58 PS AE`), prazo de 7 dias; caso contrário, "Arrependimento e' permitido somente
  para Internet e Cooporativo".
- **Avaria estética** (`ROCOR=="A6"`): só no mesmo dia.
- **Defeito de fabricação** (`ROCOR=="A1"`): prazo fixo de 7 dias (`nPrazoMaximo=7`, hardcoded).
- Devolução de chip pós-pago: sempre redirecionada para a loja da operadora, nunca pelo GAN.

### Regra residual (quando nenhuma das regras específicas acima se aplicou — variável `ltp==.F.`)

Se `RFLAG` ainda não é `"N"`/`"L"`, aplica-se a avaliação física padrão do produto:
- Produto "no Estado" (PE)/mostruário sem defeito confirmado: **nunca** aceita troca.
- Produto incompleto (`RAV_COMPL/RET_COMPL=="N"`): bloqueado.
- Mau uso confirmado: bloqueado.
- Avariado (exceto motivo 34, "avaria detectada no ato da retirada"): bloqueado.
- `diasbase>45` e sem lista de casamento: se **sem lacre**, bloqueado definitivamente ("Produto
  Aberto com mais de 45 dias"); se **com lacre**, `RFLAG := "M"` (cobrar tributos/27,1%).
- Sem lacre (e não é ocorrência A1/A6, nem linha branca, nem NF tipo `RU`): `RFLAG := "A"` (cobrar
  taxa administrativa mínima 10%).
- Sem embalagem (mesmas exceções): `RFLAG := "E"` (idem).

Uma vez bloqueado por `"N"`, o sistema também tenta "desbloquear" automaticamente
(`trocas.prg:20631-20645`) se a condição que gerou o bloqueio deixou de existir (ex.: motivo do
bloqueio era "Incompleto" e o produto passou a estar completo).

Fonte: `trocas.prg:20347-20654`.

---

## Cobrança de taxa administrativa / valor de crédito (RCT_VR)

Quando `RFLAG` está em `{E, A, M}` (produto sem embalagem, aberto, ou lacrado com mais de 45 dias) e
o operador edita o campo `RCT_VR` (valor de crédito/desconto a ser efetivamente devolvido ao
cliente), o sistema calcula um valor-piso `v`:

```
nPercAdm := if(RFLAG=="A", 30, 10)     // default: 10%, exceto produto aberto (30%)
// usuário privilegiado (lista hardcoded de nomes + grupo regional/gerência) pode ajustar
// o percentual manualmente (0 a 30%) SOMENTE quando RFLAG=="A"
v := if(RFLAG in {"E","A"}, valor_produto * nPercAdm/100, 0)
   + if(RFLAG=="M", ValorTotalNF * 0.271, 0)     // 27,1% fixo — recomposição de tributos
```

O valor informado em `RCT_VR` não pode ser menor que `v`, salvo para master/usuários privilegiados
(`myat(sen_nome, "FLAVIOAM__MARIAGB_JOICELY_FABIANA_MARCELOC_RAQUEL_TATHI_")` ou grupo regional/
gerência), e mesmo estes, se baixarem o valor em mais de R$ 2,00 abaixo do piso, são obrigados a
preencher uma justificativa (`RCT_DESC`, mínimo 6 caracteres) — caso contrário o sistema grava
automaticamente "O Aprovador nao informou porque baixou de R$ X p/ R$ Y".

**[VALIDAÇÃO HUMANA NECESSÁRIA]**: o percentual de 10%/30% e a taxa fixa de 27,1% são regras de
negócio codificadas como constantes; confirmar com a área fiscal/financeira se ainda são os
percentuais vigentes antes de portar para o novo sistema.

Fonte: `trocas.prg:4903-4958`.

---

## Regras de aprovação / alçada

Diferentemente de um sistema com "limite de valor" único, o GAN implementa a alçada de aprovação do
checklist **por grupo de usuário e por janela de tempo**, não por valor monetário da troca (exceto
indiretamente, via `RCT_VR`/taxa administrativa acima). Há dois pontos de aprovação distintos:

### 1) Aprovação com pendências (`campo=="ival>0"`, checklist incompleto)

Quando existem itens obrigatórios não preenchidos (`lRequerido`) mas o operador tenta liberar assim
mesmo, a aprovação "fora da regra" (`RFORAREGRA := .T.`) só é permitida para:
- `master` (nível `'0'` em `GANSENHA`); ou
- usuário do grupo regional / roteiro `_APROVA_CHECKLIST`; ou
- `GANSENHA->SGRP` igual a `"SAC"`; ou
- `GANSENHA->SGRP` em `{GER_LOJA, GTE.LOJA, SUB-GER_LJ}` **e** a NF tem no máximo **30 dias**
  (`Date() - FRSAID->SDTDOC <= 30`); ou
- lista hardcoded de usuários (`_MARCELOC_VALDERES_`) para tabelas de venda `< "79"`.

Adicionalmente, se a condição de pagamento da NF é `"DS"` (BNDES) e o subtipo não é 7/8, só pode ser
aprovado por usuário do Corporativo/Diretores (grupo `.MTZ_CORP`) — mesmo o master é bloqueado se
não pertencer a esse grupo (`trocas.prg:4757-4766`).

### 2) Aprovação-padrão da ficha (campo `RAPROV` vazio, checklist completo)

Exige autenticação (usuário + senha) e, então, checa se o usuário é elegível:
- `master`; ou
- se `RDOASAC=="S"` (autorização de fabricante/DOA-SAC): só grupo SAC pode aprovar; ou
- (regra "padrão", quando não é DOA/SAC): cargo contém `"GTE"` **e** NF com até 30 dias; ou lista
  hardcoded de usuários por tabela (`FABIANA`, `ALEXA` para tabela 58, `MARIAGB`/`JOICELY` para
  tabelas `92/71/LC/PS`); **e**, adicionalmente, a ocorrência não pode ser `{A3, JP, JR}` e, se for
  coleta, a ocorrência também não pode ser `{A1, A6}` (exceto para filiais especiais 18/19/22/23);
  ou
- cargo contém `"SAC"` **e** (é coleta **ou** ocorrência em `{A3, JP, JR}`); ou
- lista hardcoded adicional por tabela (`92_51_58_59_74`) + usuários (`RAQUEL/MEILY/ALEXPM/TATIANAA`)
  ou grupo da régua `_admlibtrocas`.

Regra adicional: se o motivo é um dos "Forma de Pagamento / Endereço Errado / Divergência de
Estoque / Erro de Impressão" (`{20, 23, 25, 28}`), a aprovação só pode vir do **gerente/gerente
trainee da tabela vendedora** (verificado contra `FTABVEN`), com a mesma janela de 30 dias — a
mensagem de erro é explícita: "Devolucao pelos motivos Forma de Pagamento, Endereco Errado,
Divergencia Estoque e Erro Impressao somente podem ser aprovados pelo Gerente/Gte.Traine da tabela
VENDEDORA ate 30 dias ou masters".

Regra BNDES (`SCPGTO=="DS"`) aplica-se aqui também, com a mesma restrição ao grupo `.MTZ_CORP`.

Cancelamento da **tabela 66** exige obrigatoriamente aprovação do master
(`trocas.prg:4720-4722`: "Cancelamento da tabela 66 necessita de aprovacao do master...").

**[VALIDAÇÃO HUMANA NECESSÁRIA]**: várias listas de usuários específicos por nome estão
"hardcoded" no código-fonte (`FABIANA`, `ALEXA`, `MARIAGB`, `JOICELY`, `RAQUEL`, `MEILY`, `ALEXPM`,
`TATIANAA`, `MARCELOC`, `VALDERES`) — comentários no próprio código (ex. "SR9226138 - Retirada de
Hardcode de usuarios desligados") indicam que esta é uma prática conhecida e problemática, ainda em
uso; ao reescrever, substituir por papéis/grupos de segurança reais, e confirmar com o time de
negócio se esses usuários nomeados ainda são válidos.

Fonte: `trocas.prg:4708-4899, 4813-4899`.

---

## Motivo e ocorrência — regras adicionais de habilitação

Além da tabela de motivos (`FTROCAS_MT`) e ocorrências (`FC_OCORR`) já mapeadas na Fase 1, o código
aplica travas específicas na seleção do motivo (dentro de `AcaoProc`, ramo `left(campo,7)=="rmotivo"`,
`trocas.prg:4063-4213`):

- Motivos `36`/`38` com `RTIP_TROCA` em `{02,03,05,06}` (trocas/cancelamentos com entrega ou
  coleta): bloqueados se já passaram **7 dias** da data de entrega (`Passou7DiasDtEntrega()`).
- Motivo `24`: reservado ao depto. SAC Matriz (ou master).
- Motivo `35`: exige que a condição de pagamento seja Cartão de Crédito (`EhCondicaoCCredito`).
- Ocorrência `M6` (arrependimento) só é válida se a tabela de venda **não** for de loja física
  (`FCADTAB->TNEG<>"LJ"`) — "(M6) Ocorrencia exclusiva para Compras SEM o comparecimento na Loja".
  Se o usuário tentar, o sistema desfaz a alteração de motivo automaticamente.
- Ao trocar de motivo, se a ficha estava bloqueada (`RFLAG=="N"`), o bloqueio é limpo e
  `tr_regra_troca()` roda novamente (recomputa elegibilidade do zero).
- Regras de "avaria/lacre" automáticas por ocorrência: `K9` desmarca "troca pelo mesmo produto";
  `N3` (avaria no ato da entrega) força `RAV_LACRE="N", RAV_DEF="N", RAV_AVARIA="S"`; `A6` (avaria
  estética) força `RAV_AVARIA="S", RAV_LACRE="N"`; `A1` (defeito funcional) força
  `RAV_USOU="S", RAV_DEF="S", RAV_LACRE="N"` e, se não é troca/cancelamento com coleta, também marca
  `RTF_DEF="S"`; `N5`/`N7` ("não atendeu as necessidades"/"produto presente") forçam `RAV_LACRE="S"`.
- **Click & Collect**: se o pedido é do modelo Click & Collect (`FCPED_AT->CCODTABOR=="CC"`) e o
  usuário não é do SAC, só pode selecionar motivo se a avaliação indicar Defeito Funcional ou
  Avaria — "Este motivo n�o pode ser escolhido, Nota fiscal modelo Click & Collect".
- **TeleVendas Retira em Loja**: regra análoga para pedidos `eh_tlv_retira`, liberando apenas se
  usuário é SAC ou está autorizado via `lib_dev_tlv()` (cargo RH `1128` ou grupo `_GESTORTLV`).
- **Notas FBA** (Fulfillment by Amazon): cancelamento (subtipos 4, 5, 6, 10) é **bloqueado
  incondicionalmente** — "Cancelamento bloqueado! Esta é uma nota fiscal FBA (Fulfillment by
  Amazon). Notas FBA não podem ser canceladas pelo módulo de trocas." (`trocas.prg:3804-3807`,
  demanda `DMND0002177`, 25/06/2026 — mudança recente).
- **Estorno automático via Pix** (`DMND0002137`, 2026): para cancelamento/troca com coleta em
  condição de pagamento Pix, o sistema não permite estorno com coleta — gera crédito para o pedido
  em vez disso (`trocas.prg:3809-3812`).

Fonte: `trocas.prg:3756-3785, 3803-3812, 4063-4213`.

---

## Geração de ORM (Ordem de Retirada de Mercadoria / coleta)

### Quando é gerada
Sempre que o subtipo da ficha é "com coleta" (`RTIP_TROCA` 3 ou 6) e o processo é confirmado em
`MAIN` (`trocas.prg:18637-18707`):

1. Localiza-se o endereço de coleta do cliente via `enderEnt(ftrocas->rcli)`
   (`trocas.prg:11236`); se o cliente não tem endereço cadastrado (`nSeqEnder==0`), o processo é
   **abortado** e retorna ao início do programa (`Loop`) — a ficha não avança.
2. **Escolha da transportadora**: o operador escolhe entre "FastShop" (frota própria) ou "Outras"
   (`trocas.prg:18524-18583`). Se optar por "Outras" e a filial da NF pertencer à régua `_filrs`
   (RS **[INFERÊNCIA]**), a opção é **bloqueada**: "A Troca-Coleta para esta filial esta disponivel
   somente para frota Fast Shop." Ao escolher "Outras", o transportador é buscado em `SCADGER`
   (cadastro de transportadoras) e confirmado numa lista (`myachoice`). Se não escolher nenhuma, a
   variável fica vazia e o sistema cai no fallback `NomeTipoTransportadora("2", ffir)`
   (transportadora padrão tipo 2 da filial). Se a filial não é de estoque próprio
   (`_filsocd`) ou não há pedido/NF, usa `NomeTipoTransportadora("1", ffir)`; caso contrário, herda
   a transportadora já definida no pedido original (`FCPED_AT->CRETIRA`).
3. `gera_orm(...)` (`trocas.prg:1427-1667`) é chamado com empresa, filial (regra especial: filial
   `"2G"` quando `lVenda_X4` — fluxo "Operador Logístico Fast Shop", `DMND0001872`, 2025), ficha,
   cliente, endereço, transportadora escolhida, itens/filiais/quantidades selecionados e o código da
   transportadora.
   - Internamente, `gera_orm` primeiro precisa localizar a **NF "R4"** (NF real, com ICMS>0, ou tipo
     em `{VM, RU, RM, R4, N3, W1, W5}`, ou rastreada via `FRS_REM` para VO→remessa) que efetivamente
     movimentou o produto — sem essa NF de referência real, **a ORM não é gerada** e o processo é
     abortado com a mensagem `"Nao foi possivel gerar ORM, pois nao encontrei a NF R4.^Contate Depto
     TI!"` (`trocas.prg:1662`).
   - Se encontrada, gera-se `RORM := PegaId("ORM")`, grava-se o cabeçalho `FTROCAS_ORM` (cliente,
     endereço, transportadora, data) e, para cada item selecionado, um registro em `FTROCAS_OCP`
     com o valor **sem encargos financeiros** (`ValorSemEncargos`, calculado a partir da data-base
     de referência — data da NF original, ou, se for devolução de remessa, a data da "VF"
     correspondente).
   - Se o cliente é contribuinte (`IsContribuinte`), os campos de NF Série 2 (`RFILNFS2, RNFS2,
     RSERIE`) ficam pré-preenchidos com valores "dummy" (`99/999999/99`) — **[INFERÊNCIA]**: sinaliza
     que para PJ contribuinte a NF de devolução não é a "NF S2" simplificada, e sim uma NF fiscal
     completa (ver seção de emissão da NF de devolução).
4. Se `gera_orm` retornar `nORM == 0` (falha), o processo GAN **volta ao início do programa** sem
   finalizar a ficha (`trocas.prg:18650-18652`) — ou seja, **coleta que falha na geração da ORM
   simplesmente não avança**; não há um estado de erro persistente na ficha, apenas nenhum avanço.
5. Em caso de sucesso: imprime-se a ORM (`imprime_orm`), grava-se `RFLAG := "C"` e `RORM := nORM` na
   ficha, e dispara-se e-mail ao Estoque (destinatário varia por filial: `.ADM_RIBP` para filial 19,
   `.ESTOQ_RJ` para filiais do RJ, `.ADM_CTBA` para filiais do PR, `.ADM_SALVA` para filiais da BA,
   `.ESTQ_DEP` nas demais) — controlado por `RMAIL_EST` para não duplicar o envio.

### Retorno da coleta (conferência)
Quando o produto retorna fisicamente, a conferência é feita por arquivo gerado pelo coletor de
dados de estoque (`TR_LerArquivoColetor`, `trocas.prg:20739-21004`):
- Lê o arquivo `cd<filial>-<data>-n<nf>-rec.ret` (ou, para filiais WMS/SAP —
  `_WMSSAPFIL` — consulta via `WMS_Ler_Retorno_Ficha`).
- Se há **divergência** entre a quantidade coletada e a quantidade do checklist, ou (quando exige
  captura de número de série) o número de série não foi capturado: a entrada **não é efetivada**
  (`"Houve divergencia entre os dados coletados na Conferencia e os dados constantes no Checklist!
  A entrada nao sera efetivada!"`), e o sistema oferece reenviar um novo pedido de conferência ao
  coletor (`GeraPedidosColetor`) — ou seja, **coleta divergente gera um novo ciclo de conferência**,
  não um erro definitivo.
- Se o número de série coletado já pertence a outra ficha técnica de assistência (`EATEC`), a
  entrada também é bloqueada.
- Se há Hexa/IMEI cadastrado e ele não bate com a NF de origem (`ENFV<>RNFORI`) ou não é
  localizado: bloqueado com mensagens específicas.
- Em caso de sucesso, a ficha é atualizada: `RFLAG := "C"` (com dados de `RET_DT`, `RET_LACRE`,
  `RET_AVARIA`, etc., conforme o "motivo de devolução no ato" reportado pelo coletor — 0=sem
  avaria, 1=avaria, 2=defeito funcional) ou `RFLAG := "L"` (para devolução no ato, subtipo 7), e
  `RCONFERIDO := .T.`; os números de série capturados substituem o conteúdo anterior de
  `FTROCAS_D` para aquela ficha.
- Existe uma via de escape documentada para lojas **sem coletor de dados**
  (`ehDVSemColetor()`, `trocas.prg:21122-21165`): usuários autorizados na régua `_TROCA_DVSEMCOLETOR`
  (ou toda NF tipo `W3`, Fast Incentivos) podem confirmar manualmente ("Deseja continuar sem a
  utilizacao do coletor de dados?"), marcando `RCONFERIDO := .T.` sem o arquivo do coletor.

Fonte: `trocas.prg:1427-1667 (gera_orm), 11236 (enderEnt), 18637-18707 (MAIN), 20739-21004
(TR_LerArquivoColetor), 21122-21165 (ehDVSemColetor)`.

---

## Geração da NF de devolução/entrada

O tipo de documento gerado depende do perfil fiscal do cliente:

- **Cliente Pessoa Jurídica contribuinte** (`IsContribuinte(...)==.T.`): gera-se uma **entrada
  fiscal completa** (função `entradaPJ`, `trocas.prg:2384-2703`), com cálculo de base/valor de ICMS,
  IPI, PIS e COFINS item a item (a partir de `FTROCAS_IT`), chamando a rotina padrão `entrada(...)`
  do GAN, que grava `ERENT`/`ERECOMP` como um remito de entrada real. O tipo de documento de entrada
  é mapeado a partir do tipo de documento de saída original: `DV→DV/RR/D5/RR/RR/N4/W2/W2/W4`
  conforme a tabela `xtpOri`/`xtpNovo` (`trocas.prg:5803-5804`).
- **Cliente não contribuinte** (pessoa física ou PJ não contribuinte): gera-se uma **"NF Série 2"**
  simplificada (`DigNFS2`, `trocas.prg:453-1427`), condicionada a existir uma ORM vinculada e não
  cancelada, com NF S2 já emitida e validada no SEFAZ (para NF-e). O tipo de documento de devolução
  é derivado do tipo original: `MF/VF/N1/W1/W5→DV`? *(mapeamento efetivo em `DigNFS2`)*:
  `R5→D5`, `RM/RB/RU→RR`, `VM→DV`, `N3→N4`, `W1/W5→W2`, `W3→W4`; tipos não mapeados são bloqueados
  ("Tipo de NF nao previsto para devolucao !").
  - Bloqueio explícito para devoluções físicas de filial que não seja "33-CD Cajamar II" fora do
    Estado de SP em regime especial (`Valida_FilDev`, `trocas.prg:18944-18980`, ver mensagens
    citadas na seção de erros).
  - Bloqueio se a NF S2 não passou pela validação do SEFAZ nem está em contingência
    (`Valida_NF_Entrada_SEFAZ`).
- Este fluxo é chamado por `verif_s2()` (`trocas.prg:395-439`), que só é acionado quando o subtipo é
  "com coleta" (3 ou 6) **e** o cliente **não** é contribuinte — para contribuinte (PJ), a rota é
  sempre `entradaPJ`, mesmo em fluxo de coleta.
- Para os demais subtipos (sem coleta), a NF de devolução/troca é montada e emitida dentro de
  `prepara_nf()` (`trocas.prg:6048` em diante), chamada por `montaMov()`
  (`trocas.prg:5895`) sempre que há pelo menos um item mapeado para movimentação (`ikey>0`).

Fonte: `trocas.prg:395-1427 (verif_s2/DigNFS2), 2384-2703 (entradaPJ), 5771-6048 (montaMov),
6048+ (prepara_nf)`.

---

## Finalização do processo

Ao final de `montaMov()` (`trocas.prg:5933-5950`):
- Se houve itens de movimentação (`ikey>0`) e `prepara_nf()` teve sucesso: `RFLAG := "C"` se ainda
  falta retorno de coleta (subtipo 3/6 sem `RET_DT` preenchida), senão `RFLAG := "F"`.
- Se não houve nenhum item de movimentação: idem, calculado sobre a mesma condição.
- Sempre que `RFLAG` chega a `"F"`: `RPROC := .T.` e `RDTALTERA := date()` — este é o marcador
  definitivo de "processo finalizado" usado em toda a base (ex.: `cancela_orm.prg:123` recusa
  cancelar ORM de ficha já com `RFLAG=="F"`: "Ficha informada ja esta efetivada!").
- Efeitos colaterais adicionais na finalização: liberação/bloqueio da agenda de instalação
  (`FAGINST`) quando a NF é `VF`/`MF` com devolução total; remoção do pedido da fila de limitador de
  pedidos (se habilitado via régua `_LIMITE_PED_LIGADO_`).

Fonte: `trocas.prg:5933-6045 (montaMov), 9759, 9764 (marcação de RPROC/RFLAG em outro ponto de
MAIN)`.

---

## Cancelamento de ficha / ORM (`cancela_orm.prg`, `acc_liberaorm.prg`)

Estes são programas **independentes** de `trocas.prg` (rotinas de manutenção/suporte, tipicamente
usadas pelo TI/SAC para desfazer uma ORM problemática), mas manipulam as mesmas tabelas.

### `cancela_orm.prg` (877 linhas, lido na íntegra)

Fluxo interativo (`Procedure cancela_orm()`, `cancela_orm.prg:9`):
1. Operador informa ORM, número da ficha e código do cliente.
2. **Particularidade recente**: se a ficha informada não existir em `FTROCAS`, o programa **cria um
   registro vazio** só com `REMP`/`RFICH` para poder prosseguir (`cancela_orm.prg:111-119`,
   comentário "Caso a ficha nao existir para o cancelamento, vai ser criado um registro somente para
   seguir com o mesmo - 24/09/2025 - vgenovez") — **[PONTO DE ATENÇÃO]**: isto cria fichas "órfãs"
   propositalmente; confirmar se este comportamento deve ser preservado no sistema novo ou se deveria
   antes recusar o cancelamento.
3. Validações antes de prosseguir: ficha já finalizada (`RFLAG=="F"`) bloqueia; ORM não encontrada
   ou já cancelada (`RCANC`) bloqueia; ORM não pertence à ficha informada, ou cliente não confere,
   bloqueia.
4. Se a ORM está vinculada a um pedido/NF "TP" (troca por crédito usado como pagamento em nova
   compra) ainda ativo, pede confirmação extra e, se confirmado, **desvincula** (`RKEYPED_TP` e
   `RKEYNF_TP` são limpos) antes de seguir — com log de auditoria (`logtxt(..., "cancela_orm_tp")`).
5. Valida permissão do usuário pela filial da ficha (`Valida_FilUsr`).
6. Se a ORM já tem uma **NF Série 2 (NF-e)** emitida e válida no SEFAZ (não cancelada): o
   cancelamento requer confirmação e então **gera uma NF de saída simbólica** ("Outras Saídas")
   para reverter a entrada, com tipo mapeado do documento de entrada original: `DV→OM`, `RR→OK`,
   `D5→ON`, `N4→OL`, `W2→OI`. Chama `NF_OUTRAS(...)` para emitir essa NF de estorno.
   - Após emitida com sucesso: marca a NF Série 2 original como cancelada (`FNFS2->SCANC := .T.`,
     grava a NF de cancelamento vinculada), baixa o crédito gerado em `TCREC` (se ainda não havia
     sido baixado por outra origem que não Financeiro/Sistema), remove o vínculo da NF original com
     a entrada (`FRSAID->SNFENTR`) ou os registros de devolução parcial em `FRSDV`, remove pendências
     de `EDEVPROD`, e atualiza `FICTRL_PED` (Fast Incentivos) zerando o vínculo de NF de devolução.
   - **Se a NF de estorno não for gerada** (`nfDV<=0`): o processo é interrompido com
     "Nota de Devolucao nao gerada!" — a ORM **não** é marcada como cancelada, evitando estado
     inconsistente.
7. Se **não** há NF Série 2 (ORM ainda não chegou a gerar NF), pede confirmação simples e pula
   direto para o passo final.
8. Passo final, sempre: `FTROCAS->RFLAG := "L"` (a ficha volta a ficar liberada, não finalizada) e
   `FTROCAS_ORM->RCANC := .T.`, `RUSER := usuário`, `RDTCANC := hoje`.
9. Todo o fluxo é fortemente instrumentado com `logtxt(..., "cancela_orm_nf")` — praticamente cada
   passo grava uma linha de log, o que sugere histórico de bugs de produção difíceis de
   diagnosticar neste processo (confirmado pelos comentários "chamart - PR001372", "vgenovez -
   24/09/25").

### `acc_liberaorm.prg` (131 linhas, lido na íntegra)

Programa mais simples e específico: **libera uma ORM que está vinculada a uma NF "TP"** (nota
fiscal ou pedido gerado usando o crédito da troca como forma de pagamento — "Troca por Crédito"),
sem cancelar a ORM em si.
1. Operador informa ficha, ORM e cliente.
2. Se a ORM já está cancelada, bloqueia.
3. Se a ORM não está vinculada a nenhuma NF/pedido "TP" (`RKEYNF_TP`/`RKEYPED_TP` ambos vazios):
   mensagem "ORM ja desvinculada..." e não faz nada.
4. Se vinculada só a um **pedido** (ainda não virou NF): direciona o usuário para outra rotina
   ("GAN 9 ^ORM - LIBERA PARA SER UTILIZADA PEDIDO") — este programa não trata esse caso.
5. Se vinculada a uma **NF TP** já emitida: localiza o remito de entrada (`ERENT`) correspondente e
   o crédito em `TCREC`; se o crédito ainda não foi baixado (ou foi baixado por Financeiro/Sistema),
   pede confirmação e então: marca `TCREC->RBAIX := .T.` (baixa forçada, `RUSERBX := "SISTEMA"`,
   `ROCORR := "XX"`) e limpa `RKEYPED_TP`/`RKEYNF_TP` da ORM — devolvendo a ORM ao pool "livre" (sem
   estornar a NF em si, diferente de `cancela_orm.prg`).

Fonte: `cancela_orm.prg:1-877` (íntegra), `acc_liberaorm.prg:1-131` (íntegra).

---

## Regra de "cortesia" (`SUPDIGCORT`) — nenhum contexto adicional encontrado em `trocas.prg`

A Fase 1 já registrou, em
[03-trocas-devolucoes-garantias.md](../data-model/03-trocas-devolucoes-garantias.md) (via
`docs-claude/appendix/ressalvas-criticas.md`), a incerteza do próprio autor sobre a regra "cortesia
perdida após a 2ª troca", ligada à tabela `SUPDIGCORT`. Uma busca exaustiva por `SUPDIGCORT` e
`cortesia` em todo `trocas.prg` **não retornou nenhuma ocorrência** — o alias `supdigcort` só é
referenciado em `caixa_lib.prg` (rotina de fechamento de caixa, fora do escopo deste documento,
função de localizar produtos/serviços elegíveis à transferência ao pagar uma NF nova com crédito de
uma devolução: `caixa_lib.prg:12765-12782`). Portanto, **não há mais contexto sobre "cortesia" no
núcleo do fluxo de trocas** além do já documentado na Fase 1; a leitura de `caixa_lib.prg` fica fora
do escopo deste documento (módulo de caixa/PDV) e deve ser tratada por um documento de regras de
negócio próprio do caixa, se necessário.

Fonte: busca `grep -i "SUPDIGCORT|cortesia" trocas.prg` (zero resultados); `caixa_lib.prg:12765-12782`.

---

## Mensagens de erro/alerta literais mais relevantes (citação direta)

Reunidas aqui por relevância de regra de negócio (lista não exaustiva — há mais de 100 chamadas
`MyAlert`/`myalert`/`msg` no arquivo; ver `trocas.prg` para o inventário completo):

- `"Nao foi possivel gerar ORM, pois nao encontrei a NF R4.^Contate Depto TI!"` — `trocas.prg:1662`
- `"A N.F. Serie 2 para realizacao da coleta ainda nao foi emitida !"` — `trocas.prg:594`
- `"Cancelamento bloqueado!^Esta é uma nota fiscal FBA (Fulfillment by Amazon)..."` — `trocas.prg:3805`
- `"O estorno com coleta nao eh permitido.^Sera gerado um credito para este pedido."` — `trocas.prg:3810`
- `"Cancelamento permitido somente p/ motivo Arrepend.CDC Art. 49"` — `trocas.prg:20427`
- `"Cliente nao pode ter usado o produto"` — `trocas.prg:20434`
- `"Troca permitida somente ate 7 dias"` — `trocas.prg:20460`
- `"Excedido Prazo 15 dias p/..."` — `trocas.prg:20415-20419`
- `"Existem campos neste check-list que devem ser preenchidos/corrigidos.^Sem o ajuste desses
  campos o check-list nao podera ser aprovado !"` — `trocas.prg:4734-4736`
- `"A aprovacao deste CheckList so podera ser realizada pelo^Depto. do Corporativo ou Diretores por
  se tratar de venda^com condicao de pagamento BNDES"` — `trocas.prg:4760-4763`
- `"Devolucao pelos motivos Forma de Pagamento, Endereco Errado,^Divergencia Estoque e Erro
  Impressao ^somente podem ser aprovados pelo Gerente/Gte.Traine^da tabela VENDEDORA ate 30 dias ou
  masters"` — `trocas.prg:4870-4871`
- `"Cancelamento da tabela 66 necessita de aprovacao do master..."` — `trocas.prg:4721`
- `"Houve divergencia entre os dados coletados na ^Conferencia e os dados constantes no Checklist !
  ^A entrada nao sera efetivada !"` — `trocas.prg:20792-20794`
- `"A Troca-Coleta para esta filial esta disponivel somente^para frota Fast Shop."` —
  `trocas.prg:18531`
- `"Filial de devolucao informada nao e permitida!^Devolucao de produtos permitida apenas^na filial
  33-CD Cajamar II do Estado de SP"` — `trocas.prg:18953`
- `"Esta nota fiscal ja foi devolvida integralmente !^Contacte suporte de TI !"` — `trocas.prg:20684`
- `"Numero de Itens da ficha diferente do^Numero de Itens da Nota Fiscal"` — `trocas.prg:21318`
- `"Ficha informada ja esta efetivada!"` — `cancela_orm.prg:124`
- `"ORM cancelada: ..."` / `"Nao achei a ORM informada: ..."` — `cancela_orm.prg:126-128`
- `"Nota de Devolucao nao gerada!"` — `cancela_orm.prg:838`
- `"ORM ja desvinculada' liberada da NF TP para uso ou cancelamento"` — `acc_liberaorm.prg:55`
- `"NF TP ok no sistema nao pode ser liberada da ORM"` — `acc_liberaorm.prg:67`

---

## Comentários do autor que revelam contexto/dúvida/bug conhecido

- `AcaoProc`, cabeçalho: comentário de estados do `RFLAG` inclui `P` ("Em processo") que não aparece
  em nenhuma atribuição encontrada no restante do arquivo — possível estado legado/morto
  **[INFERÊNCIA]**.
- `trocas.prg:1660-1662`: comentário "Ira montar a mensagem de erro para melhor visualizacao do
  problema" antes do bloqueio por NF R4 não encontrada — sinaliza que esse é um erro operacional
  conhecido e recorrente o suficiente para merecer tratamento de UX dedicado.
- `trocas.prg:3868-3869` (comentado/desativado): regra antiga de bloqueio de ORM quando
  `lVenda_x4` e filial diferente da filial da ficha foi comentada em 28/10/25 (demanda
  `DMND0001872`, "Operador Logístico Fast Shop") — indica mudança de modelo logístico em curso;
  confirmar se a regra desativada deve ou não ser reintroduzida no sistema novo.
- `trocas.prg:12/`, `cancela_orm.prg:111-119`: criação automática de ficha "vazia" quando não
  encontrada — comentário do autor confirma que é um ajuste pontual (24/09/2025) para permitir
  seguir com o cancelamento mesmo sem ficha, o que foge do modelo de dados esperado (`FTROCAS`
  deveria sempre preceder `FTROCAS_ORM`).
- Duplicação de código comentado em `cancela_orm.prg` (bloco de checagem de `RKEYNF_TP`/`RKEYPED_TP`
  aparece uma vez comentado logo acima da versão ativa, `cancela_orm.prg:133-144` vs. `146-178`) —
  sinal de uma correção recente onde o bloco antigo foi mantido como referência histórica em vez de
  removido.
- Vários blocos inteiros de `entradaPJ`/`inic_ficha` relacionados a `R5`/`lNFR5` (RFS36426) estão
  comentados com `***` (código morto preservado) — não foram considerados na reconstrução das
  regras vigentes, mas indicam uma feature de "venda futura R5" que foi desativada.

---

## Pontos que exigem validação humana antes de reimplementar em Java

1. **Percentuais de taxa administrativa (10%/30%) e tributos (27,1%)** hardcoded em `AcaoProc`
   (`trocas.prg:4907-4922`) — confirmar vigência atual com a área fiscal/financeira.
2. **Listas de usuários "hardcoded" por nome** nas regras de alçada (dezenas de ocorrências,
   `trocas.prg:4753, 4824-4836, 4850-4852, 4912, 4927, 4937` etc.) — devem virar papéis/grupos de
   segurança reais, não nomes de pessoas; confirmar com RH/TI quem está ativo hoje.
3. **Prazos fixos codificados** (7, 15, 30, 45 dias, 1 dia para celular) — confirmar se ainda
   refletem a política comercial atual (CDC, garantia de fabricante, etc.) antes de portar como
   configuração fixa ou parametrizável.
4. **Criação automática de ficha vazia em `cancela_orm.prg`** (item acima) — decidir se deve ser
   preservada, e se sim, adicionar rastreabilidade adequada no novo sistema (motivo do
   fluxo excepcional).
5. **Regra "cortesia perdida após a 2ª troca" (`SUPDIGCORT`)** — não encontrada no núcleo do fluxo de
   trocas; se for necessária no sistema novo, deve ser buscada e validada a partir de
   `caixa_lib.prg` (fora do escopo deste documento) e confirmada com a área de negócio, já que o
   próprio autor original demonstrou incerteza sobre ela.
6. **Regra de bloqueio de ORM para vendas "X4"/Operador Logístico** (`DMND0001872`, mudança em
   curso durante 2025) — parte da lógica está sendo alterada frequentemente (múltiplos commits
   citados de jul/2025 a nov/2025); revisar com a área de logística qual é o comportamento
   definitivo antes de fixá-lo em código novo.
7. **Fluxo BNDES (`SCPGTO=="DS"`)** exige grupo `.MTZ_CORP` — confirmar se este grupo/condição de
   pagamento ainda é usado atualmente.
8. **`prepara_nf` (`trocas.prg:6048-9911`, ~3.860 linhas) não foi lida linha a linha** — é
   majoritariamente cálculo fiscal item a item (ICMS/IPI/PIS/COFINS, substituição tributária,
   DIFAL/FCP) e máscara de tela para emissão manual da NF; caso a reimplementação em Java precise
   replicar o **cálculo tributário exato**, recomenda-se uma leitura dedicada e específica dessa
   função (e de `gEntradaTs`/`gTS_Entr`, `trocas.prg:10103-12751`) por um especialista fiscal, fora
   do escopo deste levantamento de regras de fluxo/aprovação.
