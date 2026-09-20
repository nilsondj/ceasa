# Regras de Negócio — Comunicação com SEFAZ, Autorização, Cancelamento e Monitoramento de NF-e

> Sistema GAN (xHarbour/Harbour, banco Oracle). Engenharia reversa lendo o corpo real das funções em
> `monitornfe.prg`, `jrg_monitornfe.prg`, `ler_retornonfe.prg`, `revisor_nfe.prg`, `corretor_nfe.prg`,
> `nfe_corretor.prg`, `ajusta_nfe_tz.prg`, `canc_dev.prg`, `cor_nfpend.prg`, e nas funções de
> `ganlib3.prg` (~45.500 linhas — não lida por inteiro; localizada via grep por `Gera_Nfe`, `Cancela_NF`,
> `Consiste_Canc_*`, `Inutiliz*`) que implementam de fato o núcleo do fluxo. `ss_gan_cortz.prg` e
> `ss_gan_gc_importa.prg` foram inspecionados e considerados **fora de escopo** (ver seção final).
>
> Toda regra cita `arquivo.prg:linha` ou nome de função. **[INFERÊNCIA]** marca dedução sem confirmação
> explícita no código. Comentários de autor com contexto histórico são citados literalmente entre aspas.
>
> **⚠️ Risco de compliance fiscal**: os prazos legais de cancelamento/inutilização (24h SEFAZ) e as
> listas de usuários que podem *ignorar* esse prazo estão implementados como **parâmetros de sistema
> configuráveis** (tabela de "réguas" `GANREGUA`/`Regua()`), não como constantes fixas no código. Uma
> reimplementação precisa **ler o valor vigente desses parâmetros em produção** antes de assumir "24
   horas" como regra fixa — ver seção "Prazo legal de cancelamento" abaixo. Pontos assim marcados
> precisam de validação humana/contábil/fiscal antes de virar código Java.

---

## Arquitetura geral do fluxo com a SEFAZ

O GAN **não fala diretamente com a SEFAZ**. Ele monta o XML e grava/enfileira o envio para um
integrador externo (Neogrid ou NDDigital), que efetivamente comunica com a SEFAZ e devolve o
resultado. A função central que orquestra os quatro tipos de operação é `Gera_Nfe()`:

```
Function Gera_Nfe(cTipoNota, cNota, cTipoArquivo, cOutros, cpFilial, cpSerie,
                   lValidaDataCorte, lReenvio, lSemMsg)
```
(`ganlib3.prg:17147-17786`)

- `cTipoArquivo` define a operação: **1**=Emissão, **2**=Cancelamento, **3**=Inutilização,
  **4**=Cancelamento por Substituição (exclusivo NFC-e). `cTipoNota` define o documento: **S**=Saída
  (NF-e venda), **C**=NFC-e, **T**=SAT/MFE, **E**=Entrada, **R**=Serviço (NFS-e/NF-e de serviço).
  (`ganlib3.prg:17188-17200`, comentário do autor no cabeçalho da função)
- Conforme o `cTipoArquivo`, delega a montagem do XML para `Gera_Nfe_Cabecalho` +
  `Gera_Nfe_Emitente` + `Gera_Nfe_Destinatario` + `Gera_Nfe_Itens` + `Gera_Nfe_Total` +
  `Gera_Nfe_Transporte` (emissão), `Gera_Nfe_Cancelamento` (cancelamento), `Gera_Nfe_Inutilizar`
  (inutilização) ou `Gera_Nfe_CancelamentoSubst` (cancelamento por substituição de NFC-e).
  (`ganlib3.prg:17499-17530`)
- O destino do envio é decidido por via: **NDDigital** (`lViaNDD`, via `GetXMLNfeViaNDDigital()` /
  `GetXMLNfceViaNDDigital()` / `GetFilialMFE()`) ou **Neogrid** (default). Cada via tem sua própria
  fila: `NFE_NDD`/`NFCE_NDD` (NDDigital) ou `NFE`/`NFCE_INTG`/`NFCE_CONC` (Neogrid, com variante
  "concentrador" para certas filiais). O envio efetivo passa por `Gera_Nfe_EnviaESB()` quando o
  parâmetro `_ESB_GERAXML_NEOGRID` está `"TRUE"`, ou grava o XML em arquivo físico numa árvore de
  pastas (`env/loja`, `env/cds`, `cancnf/env`, `inutnf/env`, etc. — mapa completo do diretório em
  `ganlib3.prg:25500-25535`) para pickup por um processo externo. (`ganlib3.prg:17564-17605`)
- Existem integrações Java já migradas, localizadas nas pastas `Karaf_Neogrid/` e `Karaf_NDDigital/`
  do repositório (fora do escopo `.prg`) — confirmando que a comunicação real com a SEFAZ já roda em
  um container Karaf externo, e o papel do GAN é produzir o XML e um registro de controle em
  `FR_NFE`, aguardando o retorno assíncrono.
- Todo envio (dos 4 tipos) grava/atualiza um registro em **`FR_NFE`** via `GravaFR_Nfe()`
  (`ganlib3.prg:25678-25778`), que é a tabela de controle central do ciclo de vida do documento
  fiscal eletrônico (chave: `ENT_SAI + KEYDOC_ORI`; ver também `docs-claude/data-model/01-fiscal-saida.md`
  seção **FR_NFE**).

### Vocabulário de status — `FR_NFE.STATUS`

Confirmado em dois pontos independentes do código (comentário de `GravaFR_Nfe` e a tela de consulta
do monitor), com adições posteriores:

| Código | Significado | Fonte |
|---|---|---|
| `0` | Aguardando retorno da SEFAZ | `ganlib3.prg:25718`, `monitornfe.prg:444` |
| `1` | Autorizada | idem |
| `2` | Rejeitada | idem |
| `3` | Denegada | idem |
| `4` | Cancelada | idem |
| `5` | Inutilizada | idem |
| `6` | Contingência | idem |
| `7` | Pendente de Captura de IMEI (bloqueia envio à SEFAZ até captura) | `ganlib3.prg:17641`, `monitornfe.prg:444` — Projeto "CheckOut Fase 3" |
| `8` | Cancelamento por Substituição (exclusivo NFC-e) | `monitornfe.prg:444` — PPM00218 |

`FR_NFE.STAT_CANC` (status específico do processo de cancelamento): `0`=Aguardando Retorno,
`1`=Cancelada, `2`=Erro (`monitornfe.prg:712`, `ler_retornonfe.prg` — ver adiante).
`FR_NFE.STAT_INUT` (inutilização): `0`=Aguardando Retorno, `1`=Inutilizada, `2`=Erro
(`monitornfe.prg:815`).

### Regra de proteção contra sobrescrita de status já autorizado

Achado de código recente e relevante para concorrência: se `GravaFR_Nfe` for chamado (reenvio) para
uma nota cujo `FR_NFE->STATUS` já é `"1"` (Autorizada), o novo status recebido **não sobrescreve** o
status vigente — apenas grava um log:

```
if fr_nfe->status <> "1" // 01/09/2026 - NILSON - Se a nota já estiver autorizada, não atualiza o status
  fr_nfe->STATUS := m->cSTATUS
else
  logtxt( m->cCHAVE_NF+" => ** REENVIO NF JÁ AUTORIZADA *** "+callstacktxt(), "log_nfe_status1" )
endif
```
(`ganlib3.prg:25717-25721`) — comentário do autor datado de 01/09/2026, indicando correção recente de
um bug de corrida em que um reenvio tardio (ex.: resposta de contingência chegando depois da
autorização normal) podia reverter o status de uma nota já aprovada. **[Comentário de bug histórico]**

---

## Fluxo de autorização (emissão)

1. O cabeçalho/itens/totais/transporte/dados de cobrança da NF-e são montados a partir de `FRSAID` +
   `FRSCOMP` (saída), `ERENT`+`ERECOMP` (entrada) ou `FNFSERV` (serviço), via as sub-funções
   `Gera_Nfe_*` descritas acima. (`ganlib3.prg:17307-17512`)
2. Antes de montar o XML de saída, há checagens de guarda: nota do tipo `MF` (documento não fiscal)
   não gera XML de NF-e (`ganlib3.prg:17314-17320`); se a nota tem pendência de captura de IMEI, o
   texto do XML/observações é ajustado mas o envio é suspenso — mensagens literais:
   *"Existe pendencia de captura de IMEI para esta nota fiscal e so sera aprovada na Sefaz apos a
   captura pela tela de Separacao de Produto!"* (`ganlib3.prg:17772-17776`) e a variante para
   cupom/SAT/MFE (`ganlib3.prg:17766-17770`).
3. O arquivo/mensagem é gravado, `GravaFR_Nfe(1, ...)` cria ou atualiza o registro em `FR_NFE`
   zerando os campos de cancelamento/inutilização anteriores (`ganlib3.prg:25730-25743`) — ou seja,
   ao reemitir uma nota, qualquer marcação de cancelamento/inutilização pendente anterior é limpa.
4. O retorno da SEFAZ (autorizada/rejeitada/denegada) chega **de forma assíncrma**, por um processo
   externo (Karaf/NDDigital/Neogrid) que atualiza `FR_NFE`/`FRSAID`/`ERENT` diretamente — o mecanismo
   legado que lia XML de retorno em pastas locais (`ler_retornonfe.prg`) está **desativado** (ver
   seção dedicada abaixo). Isso significa que **a lógica autoritativa de tratamento do retorno da
   SEFAZ, hoje, não está nos fontes `.prg` analisados** — está no lado Karaf/integrador (fora do
   escopo desta engenharia reversa). **[INFERÊNCIA]** — recomenda-se localizar e analisar o código
   Java/Karaf correspondente antes de reimplementar esta etapa, pois os códigos de status SEFAZ
   (100/150 autorizada, 101 cancelamento autorizado, 103 inutilização autorizada, etc.) só puderam
   ser confirmados no código legado comentado (ver abaixo), não no fluxo ativo.

### Mensagens de erro/alerta literais da emissão
- `"Funcao GERA_NFE somente gera o XML de NF-e"` — chamada indevida para nota que não é NF-e modelo 55
  (`ganlib3.prg:17332`)
- `"Funcao GERA_NFE somente sera XML de CF-e SAT"` (`ganlib3.prg:17354`)
- `"Funcao GERA_NFE somente sera XML de NFC-e"` (`ganlib3.prg:17362`)
- `"Chave da NFE esta vazia !"` — falha ao gerar a chave de acesso (`ganlib3.prg:17733`)

---

## Contingência

O modelo de contingência é o padrão nacional de tipos de emissão (`tpEmis`), documentado em
`docs-claude/appendix/_consolidado_analises_legadas.md` (arquivo `DOCUMENTACAO_MAPEAMENTO_NFE.md`,
seção "Casos Especiais"):

| tpEmis | Significado |
|---|---|
| 1 | Normal (não é contingência) |
| 2 | Contingência FS-IA |
| 3 | Contingência SCAN |
| 4 | Contingência DPEC |
| 5 | Contingência FS-DA |
| 6 | Contingência SVC-AN |
| 7 | Contingência SVC-RS |
| 9 | Contingência off-line da NFC-e |

Fonte: `_consolidado_analises_legadas.md` (linhas ~6487-6497). **[Fonte secundária — não confirmada
diretamente com grep de `tpEmis` nos `.prg` além dos valores 1/4/5/6/7 vistos no código legado de
`ler_retornonfe.prg`]**.

No código ativo:
- `FR_NFE->STATUS == "6"` representa explicitamente "Contingência" (ver tabela de status acima), e
  esse status **bloqueia o cancelamento**: mensagem literal
  *"NFe emitida a modo de contingencia.^Nao sera permitido o cancelamento!"*
  (`ganlib3.prg:16526`, dentro de `Consiste_Canc_Saida`; idêntico em `Consiste_Canc_Entrada`,
  `ganlib3.prg:16743`). Ou seja: **uma nota emitida em contingência não pode ser cancelada pelo fluxo
  normal do GAN enquanto está nesse status** — precisa primeiro ser transmitida/regularizada.
- No código legado (desativado) de `ler_retornonfe.prg`, a pasta `ret_cont` tratava especificamente o
  retorno de notas emitidas em contingência: a chave de acesso original é reconstruída trocando o
  dígito de `tpEmis` por `"1"` (`cCHAVORI_CONT := SubStr(hRetorno:chNFe,1,34)+cTpEmis+SubStr(...)`,
  recalculando o dígito verificador via `DvNFe()`), e a chave em `FRSAID`/`ERENT` é efetivamente
  **substituída** pela chave de contingência processada, exceto para UFs na régua `_UFNFE1.10` (regra
  de exceção para layout NFe 1.10) — `ler_retornonfe.prg:713-760` (bloco comentado). Isso confirma que
  a chave de acesso de uma nota pode mudar após reprocessamento de contingência — **importante para
  qualquer chave estrangeira baseada em `SCHAVE_NFE`** em um novo schema.
- A leitura de retorno por pasta (`ret_ok`, `ret_cont`, `ret_erro`, `cancnf`, `inutnf`, `nf_entrada`)
  está **inteiramente comentada** em `ler_retornonfe.prg`; a única linha ativa da rotina é:
  `MyAlert("Rotina Desativada!")  // Com a implantacao do Karaf nao funciona mais este processo.`
  (`ler_retornonfe.prg:15`) — comentário do autor confirmando que a leitura de retorno por arquivo XML
  foi **substituída pelo processo Karaf** (containers `Karaf_Neogrid/`, `Karaf_NDDigital/` no
  repositório). O código comentado permanece como a **única fonte disponível nos `.prg`** dos mapas de
  status SEFAZ → campos GAN (100/150→autorizada, 101→cancelamento autorizado, 103→inutilização
  autorizada, faixas de erro 218/220/240 para cancelamento e 201/206/224/240/241/453/454 para
  inutilização) — ver função `cRetornoNFe()` comentada, `ler_retornonfe.prg:174-1026.`
  **[INFERÊNCIA — regra histórica, pode não refletir 100% o comportamento atual do Karaf]**

---

## Cancelamento de NF-e

### Onde o cancelamento pode ser disparado
1. **Monitor de NFe** (`monitornfe.prg` / `jrg_monitornfe.prg`), opção "2-Cancelar NF" do menu de
   ações do browse de consulta (`NFE_Dbedit`, `monitornfe.prg:1147,1161-1287`).
2. **`canc_dev.prg`** — tela dedicada ao cancelamento de notas fiscais de **entrada** (devoluções/
   remitos), que chama a mesma função central `Cancela_NF("E", ...)`.
3. **`ajusta_nfe_tz.prg`** e **`revisor_nfe.prg`** não cancelam notas de saída diretamente; `revisor_nfe.prg`
   apenas **detecta** notas com `SCANC=.T.` sem registro correspondente de cancelamento em `FR_NFE` e
   força a (re)transmissão do evento de cancelamento (ver seção "Monitoramento/reprocessamento").

Todos os caminhos de cancelamento de venda convergem para duas funções centrais em `ganlib3.prg`:
- **`Consiste_Canc_Saida(pKeyDoc, lSemMsg)`** (`ganlib3.prg:16385-16650`) — valida se a nota **pode**
  ser cancelada (todas as regras de negócio/legais), sem alterar nada.
- **`Cancela_NF(pES, pKeyDoc, ...)`** (`ganlib3.prg:10464-16259`, ~5.800 linhas — a maior função
  encontrada no domínio) — executa o cancelamento em si (reversões de estoque, financeiro, fichas,
  hexadecimais, etc.), assumindo que a consistência já foi validada.

Para entrada (devolução), os equivalentes são `Consiste_Canc_Entrada(pKeyDoc)` (`ganlib3.prg:16695-
16869`) e a mesma `Cancela_NF("E", ...)`.

### Passo a passo do cancelamento manual pela tela (Monitor NFe)
(`monitornfe.prg:1161-1287`)
1. Usuário seleciona a opção "2-Cancelar NF" sobre uma nota no browse de consulta.
2. Verificação de permissão: usuário precisa constar na régua `_FISCALST` ou ser `master`
   (`sen_nome` em `Regua("_FISCALST")`), senão: *"Voce nao tem acesso a esta opcao !"*
   (`monitornfe.prg:1189-1191`).
3. Bloqueio por status: se `FR_NFE->STATUS` estiver em `{0,2,3,4,5,6,7,8}` (ou seja, **só é permitido
   cancelar nota com status `1`=Autorizada**), a tela mostra:
   *"Esta nota nao pode ser Cancelada !"* + *"Esta nota esta com Status <descrição>"*
   (`monitornfe.prg:1194-1197`).
4. Se a nota já tem uma tentativa de cancelamento em andamento sem protocolo confirmado
   (`FR_NFE->PROT_CANC` vazio e `FR_NFE->DTENV_CANC` preenchido), o sistema não tenta cancelar de
   novo — oferece apenas **reenviar o evento de cancelamento já registrado**:
   *"Deseja reenviar cancelamento da NF ... a Sefaz ?"* → `Gera_nfe(ent_sai, keydoc, nTPNFE_CANCELAMENTO, motivocanc_ja_gravado)` (`monitornfe.prg:1206-1220`).
5. Bloqueio de tipos de documento de "anulação": `{"W8","J8","B8","K8","O8"}` não podem ser cancelados
   — *"Nao e possivel Cancelar Notas Fiscais de Anulacao tipo <tipo> !"* (`monitornfe.prg:1224-1227`,
   referência ao projeto "Garantia de 100% dos XMLs de Entrada e Saída na base de dados da CIA").
6. Bloqueio se a nota de saída já possui uma **Nota Fiscal de Anulação** vinculada (`TemNFAnulacao()`)
   — *"A Nota Fiscal selecionada ja possui uma Nota Fiscal de Anulacao !"* (`monitornfe.prg:1230-1232`).
7. Captura da **justificativa** via `tela_motivo_cancela_nfe()` — concatena até 5 campos de 50
   caracteres e **exige mínimo de 15 caracteres** no total: *"Digitar no minimo 15 caracteres de
   mensagem"* (`ganlib3.prg:28658-28695`). Cancelamento sem justificativa: *"Cancelamento nao
   realizado !"* (`monitornfe.prg:1238-1240`).
8. Confirmação explícita: *"Confirma cancelamento da Nota Fiscal <chave> ?"* (`monitornfe.prg:1243`).
9. Chama `Consiste_Canc_Saida(cChave)` (venda) ou `Consiste_Canc_Entrada(cChave)` (entrada) — se
   falhar, aborta sem alterar nada (a própria função já exibe o motivo via `MyAlert`).
10. Chama `Cancela_NF("S"|"E", cChave, .T., justificativa)` — se falhar:
    *"Não foi possivel cancelar a Nota Fiscal !"* (`monitornfe.prg:1257,1273`).

### Regras de consistência antes de permitir o cancelamento de VENDA (`Consiste_Canc_Saida`)
(`ganlib3.prg:16385-16650`) — todas geram `MyAlert` com o texto listado e abortam:

| Condição bloqueante | Mensagem literal | Fonte |
|---|---|---|
| Nota não encontrada em `FRSAID` | `"Nao achei esta nota Fiscal no Reg.de Saidas..."` | 16437 |
| Série começa com `"C"` (cupom ECF legado) | `"Nao pode cancelar cupom ECF..."` | 16446 |
| `STIPDOC` em `{TX, TY}` (nota já estornada) | `"Nota fiscal estornada, nao pode ser cancelada.."` | 16450 |
| Data da nota anterior ao fechamento do mês fiscal (`SPARAMTO.PFIS_MES/PFIS_ANO`) | `"Mes fechado para este documento Fiscal...(Dt.NF: ... Dt.Limite: ...)"` | 16452 |
| Mês de emissão ≠ mês atual **e** usuário não autorizado (`CancNotaForaMes`, regua `_FISCAL_CANC_NFE`) | `"Nota Fiscal nao pode ser cancelada (1).^Favor entrar em contato com a Area Fiscal."` | 16454 |
| Existe pré-romaneio vinculado (`FROMPRE`) | `"N.Fiscal com Pre'Romaneio: <nro>"` | 16462 |
| Existe devolução parcial (`FRSDV`) | `"Nota fiscal com devolucao parcial..."` | 16470 |
| Nota já cancelada (`FRSAID.SCANC`) | `"NF.ja'cancelada..."` | 16474 |
| Nota já foi objeto de devolução (`SNFENTR` preenchido) | `"NF. devolvida"` | 16476 |
| Nota não é do tipo "retira" e já foi expedida (`SDTSAI` preenchido, tipo fora de `VF/OM/OK/OL/ON/OI/W3/MF`) | `"NF. ja'expedida"` | 16479 |
| Já existe conhecimento de embarque (`SCONH>0`) | `"Ja' tem Conhecimento de Embarque nao posso aceitar..."` | 16481 |
| Tipo `VF/N1/MF` com remessa emitida (`TLOJVF.VFLAG>0`) | `"Esta NF possui remessas emitidas^Cancele ou devolva as remessas primeiro."` | 16490 |
| Tipo `TA` em filial "Bloco K" com retorno `TB` vinculado ainda não fechado | `"Esta NF tipo=TA possui retornos TB vinculados^Cancele ou devolva as TBs primeiro."` | 16499 |
| SAT: referência à `FR_SAT` não encontrada (nota já emitida via SEFAZ ≥ `_DTNFE`) | `"Referencia a CF-e SAT nao encontrada.^Nao sera permitido o cancelamento!"` | 16512 |
| SAT já aprovado | `"CF-e SAT ja aprovada.^Permitido efetuar o cancelamento apenas pelo modulo TROCAS!"` | 16515 |
| SAT já cancelado/inutilizado | `"CF-e SAT ja inutilizada.^nao sera possivel efetuar o cancelamento!"` | 16517 |
| NF-e/NFC-e: sem registro em `FR_NFE` | `"Referencia a NFe/NFCe nao encontrada.^Nao sera permitido o cancelamento!"` | 16523 |
| NF-e/NFC-e em contingência (`FR_NFE.STATUS=="6"`) | `"NFe/NFCe emitida a modo de contingencia.^Nao sera permitido o cancelamento!"` | 16526 |
| **Prazo legal de cancelamento excedido** (ver seção dedicada abaixo) | `"A emissao da NFe/NFCe foi efetuada a mais de <n>hrs.^Nao sera permitido o cancelamento!"` | 16546 |
| NF-e/NFC-e ainda em processamento (`FR_NFE.STATUS=="0"`) | `"NFe/NFCe esta em processamento pela SEFAZ.^Cancelamento nao permitido."` | 16551 |
| Faturamento com NF de remessa já emitida (`FRS_ANT`) | `"Faturamento Vinculado ja' com NF.Remessa emitida..."` | 16564 |
| Existe NF de remessa vinculada mais recente (`FRS_REM`) | `"Existe NF.Remessa: <nro> Voce tem cancelar primeiro..."` | 16594 |
| (não bloqueante) nota vinculada a garantia complementar (`FRSERV`) | *alerta apenas*: `"NF.c/Gar.Complementar, proceder ajustes posteriores..."` | 16624 |

### Prazo legal de cancelamento (achado crítico de compliance)

O prazo padrão SEFAZ de 24h para cancelamento **não está hardcoded como "24"** — é lido de parâmetros
de sistema (`Regua()`), com uma regra de transição histórica e uma tabela de exceção por UF:

```
If Frsaid->sdtdoc <= Ctod("28/12/11")     // Permanece a regra antiga
   nhoras_cancelamento := 168             // 7 dias — regra pré-Nota Técnica 2011
Else
   // Aplica a nova regra de 24h ou aplica a regra de excecao por estado
   If at(ganemp->gest, regua('_PRAZONFECANCELAEXCE')) > 0
      nhoras_cancelamento := Val( SUBSTR(regua('_PRAZONFECANCELAEXCE'),
                                          3+at(ganemp->gest,regua('_PRAZONFECANCELAEXCE')), 3))
   Else
      nhoras_cancelamento := Val(regua('_PRAZONFECANCELA'))
   EndIf
EndIf

If fDiffBetw2Dates(fr_nfe->data_ret, fr_nfe->hora_ret) > nhoras_cancelamento
   If myat(sen_nome, regua("_PODECANLNFEHRS")) = 0   // RITM0039869 - Harold - Marco-2024
      cMsg := "A emissao da NFe foi efetuada a mais de "+RTrim(Str(nhoras_cancelamento))+"hrs..."
   EndIf
EndIf
```
(`ganlib3.prg:16529-16548`, idêntico para entrada em `ganlib3.prg:16746-16763`)

Implicações a validar com a área fiscal antes de portar:
- **`_PRAZONFECANCELA`**: parâmetro central com o prazo padrão em horas (presumivelmente "24", mas
  **precisa ser lido do banco de produção**, não assumido). **[requer validação humana]**
- **`_PRAZONFECANCELAEXCE`**: string codificando exceções por UF (estado), formato aparentemente
  `"<UF><3 dígitos de horas>..."` repetido — permite que certos estados tenham prazo diferente de 24h
  (há UFs com regras estaduais distintas de cancelamento). **O formato exato da string e os valores
  vigentes precisam ser extraídos do banco de produção** — o código apenas consome, não documenta o
  formato num comentário. **[requer validação humana — ponto de risco de parsing incorreto ao
  reimplementar]**
- **`_PODECANLNFEHRS`**: lista de usuários (`sen_nome`) que têm permissão para **ignorar o prazo
  legal de cancelamento** e cancelar mesmo após o vencimento das horas — mecanismo de exceção
  administrativa. Isso é uma **regra de negócio com implicação fiscal/legal direta**: cancelamentos
  fora do prazo de 24h realizados pela SEFAZ real dependem de canal alternativo (evento de
  Carta de Correção não se aplica a cancelamento; cancelamentos extemporâneos normalmente exigem
  outro tratamento fiscal/jurídico). **Recomenda-se validação explícita com a área fiscal/contábil
  sobre a legalidade e o registro de auditoria desses cancelamentos "fora do prazo"** antes de replicar
  esse bypass em Java. **[🔴 ponto de validação humana obrigatória]**
- A regra de 168h (7 dias) para notas emitidas até 28/12/2011 é puramente histórica (pré Nota Técnica
  da SEFAZ que reduziu o prazo para 24h a partir de 2012) — só relevante para eventual reprocessamento
  de dados históricos, não para novas operações.

### O que é revertido no sistema quando uma NF de saída é cancelada (`Cancela_NF`)

Função `Cancela_NF( pES, pKeyDoc, pImpressaFisica, pOBS_Canc, lAutomatico, lSemMsg, lGeraXML, lTrocas,
nEncargos, cTipoTroca)` (`ganlib3.prg:10464`, comentário: *"RFS36934 - Novo Processo de Cancelamento
NF e Bloqueio Condicao de Pagamento no GAN"*). Chamada com dezenas de tabelas abertas via
`SaveStatusAlias`/`tb()` (lista completa em `ganlib3.prg:10537-10664` e `10684-10751`), o que por si
só indica o alcance do "blast radius" de um cancelamento no GAN. Principais efeitos confirmados
lendo o corpo da função (ramo `pES=="S"`, venda):

1. **Marca o cancelamento no cabeçalho da venda**:
   ```
   SELE FRSAID
   REC_LOCK(.T.)
   REPLACE SCANC WITH .T., SUSER WITH sen_nome, SDTSAI WITH ctod(spac(8))
   DbUnlock()
   ```
   (`ganlib3.prg:11580-11583`) — grava quem cancelou (`SUSER`) e **limpa a data de saída/expedição**
   (`SDTSAI`), efetivamente "desfazendo" o registro de expedição física.
2. **Remove vínculos de antecipação/remessa** (`FRS_ANT` — deleta as linhas ligadas à chave da nota)
   (`ganlib3.prg:11563-11577`).
3. **Para documentos de crédito/débito (`STIPDOC` em `C1`/`C2`)**: remove o vínculo em
   `FEMISSAO_NF_CRED_DEB` (`ganlib3.prg:11586-11595`).
4. **Reversão de estoque**: para cada movimento de estoque original (`EMOVIMTO`) vinculado à nota, o
   sistema **não apaga** o movimento original — ele localiza o registro original e grava um novo
   movimento de estoque com os mesmos dados, mas com `MQTE` e `MVAL` **multiplicados por -1** (estorno
   por contrapartida), mantendo os demais campos idênticos:
   ```
   for i=1 to fcount()
       x := field(i)
       av[ix,i] := &x.
       if alltrim(x)=="MQTE" .or. alltrim(x)=="MVAL"
          av[ix,i] := av[ix,i]*-1
       endif
   next
   ```
   (`ganlib3.prg:14090-14097`, repetido em vários pontos análogos ao longo da função para diferentes
   tipos de movimento). **Isso é a regra a replicar**: o estorno de estoque em cancelamento de NF é
   sempre um **lançamento inverso**, nunca uma exclusão do movimento original — preserva a trilha de
   auditoria.
5. **Reversão financeira (Contas a Receber)**: parcelas em aberto (`TCREC.RBAIX = 0`, isto é, ainda
   não baixadas/pagas) vinculadas ao documento/cliente são **excluídas** (`DELETE FROM tcrec` /
   `DbDelete()`), com aviso em tela `"Elim.C.Receber"` (`ganlib3.prg:13780-13868`). Há também um ramo
   que **recria** ("Reativado C.Receber") títulos em cenários específicos (linhas ~13953-13984) —
   **[requer leitura complementar para especificar exatamente quando recria vs. quando apenas exclui;
   não coberto em profundidade nesta análise por limite de escopo]**.
6. **Fichas técnicas / hexadecimais de rastreio (IMEI/serial)**: várias seções eliminam ou
   "revinculam" registros de hexadecimal (`HEX_EST`, `HEX_TMP`, `HEX_CP`, `HEX_PEND`) associados aos
   itens da nota cancelada, liberando o produto para nova venda (`ganlib3.prg:15743-15892`,
   mensagens `"hexa. revinculado."` / `"hexa. nao achou."`).
7. **Envio da comunicação de cancelamento à SEFAZ**: ao final (fora do trecho massivo de reversão),
   se `lGeraXML` é `.T.` (default), o cancelamento aciona a geração/envio do evento SEFAZ via o mesmo
   mecanismo de `Gera_Nfe(..., nTPNFE_CANCELAMENTO, ...)` descrito na seção de autorização —
   `Gera_Nfe_Cancelamento()` monta o XML `<cancNFe>`/`<infCanc>` (ou `<nfeCancInut>` se via NDDigital)
   com `chNFe`, `nProt` (protocolo da autorização original) e `xJust` (a justificativa digitada), e
   grava `FR_NFE->MOTIVOCANC` (`ganlib3.prg:25299-25394`).
8. **Auditoria de cancelamento fora do mês corrente**: se o usuário tinha permissão especial para
   cancelar fora do mês de emissão (`CancNotaForaMes(..., .t.)`), grava log explícito via
   `GeraLogGAN("NOTA_FISCAL","CANCELAMENTO", ..., "USUARIO COM PERMISSAO PARA CANCELAR NOTA FISCAL
   FORA DO MES CORRENTE", ...)` (`ganlib3.prg:11599-11603`).
9. **Integração fiscal SAFX**: atualiza `SAFX07` (situação/data/hora de geração) para refletir o
   cancelamento em sistema fiscal integrado (`ganlib3.prg:11606-11608`).

**[INFERÊNCIA sobre alcance completo]**: dado que `Cancela_NF` tem ~5.800 linhas com dezenas de
tabelas (trocas `FTROCAS`/`FTROCAS_ORM`, EATEC, reservas técnicas, WMS/SAP via `_wmssapfil`,
GiftCard VTEX, comissões, limitador de pedidos), esta análise cobriu os efeitos de maior impacto
(estoque, financeiro, SEFAZ, hexadecimais) mas **não esgota linha a linha** os ~50 subsistemas
tocados. Para uma reimplementação completa recomenda-se leitura adicional dedicada e testes de
regressão comparando o estado do banco antes/depois de um cancelamento real em homologação.

### XML do evento de cancelamento

`Gera_Nfe_Cancelamento(cNota, cJust, aNota, cTipoNota, lSemMsg, lViaNDD)` (`ganlib3.prg:25299-25394`):
- Via NDDigital, monta um payload simplificado `<nfeCancInut><chNFe>...<xMotivoCanc>...<xMotivoInut>`
  (o mesmo elemento serve tanto para cancelamento quanto inutilização nessa via — decidido pelo
  conteúdo, não por tag separada).
- Via Neogrid/arquivo, monta o XML padrão SEFAZ `<cancNFe><infCanc><tpAmb><xServ>CANCELAR</xServ>
  <chNFe><nProt><xJust>`, com versão do layout `"1.07"` para UF=PR com data de emissão dentro da
  janela do parâmetro `_DTFIMNFE1.10`, ou `"2.00"` caso contrário (`ganlib3.prg:25372`).
- Sempre grava `FR_NFE->MOTIVOCANC := cJust` antes de retornar (`ganlib3.prg:25387-25390`), mesmo
  antes de qualquer confirmação de retorno da SEFAZ.

### Cancelamento de venda: rota alternativa (CF-e SAT / MFE) no Monitor NFe

Para notas do tipo SAT/MFE (`ent_sai == "T"`), o fluxo do Monitor é mais simples: não passa pela tela
de justificativa livre — usa uma justificativa fixa `"CANCELAMENTO MONITOR NFE"`, bloqueia se
`STATUS` for "7-Pend.Captura IMEI" (*"Este cupom nao pode ser Cancelada !"*), confirma e chama
diretamente `Consiste_Canc_Saida` + `Cancela_NF("S", ...)` (`monitornfe.prg:1161-1185`).

### Cancelamento de nota de ENTRADA / devolução (`canc_dev.prg`)

Tela dedicada (`Função Main`, `canc_dev.prg:31-360` e segue até 2696) para cancelar Notas Fiscais de
Entrada (remitos de devolução). Fluxo:
1. Captura Empresa/Filial/Número da NF de Entrada/Série/Cliente/Tipo de documento/Número do Remito.
2. **Bloqueio Amazon FBA** (achado recente, junho/2026): notas de filiais FBA não podem ser
   canceladas no GAN — *"Nao e permitido cancelar notas do faturamento FBA.^Todo cancelamento deve
   ser feito pelo portal Amazon."* (`canc_dev.prg:192-196`, `ExisteFilialFBA()`); e bloqueio adicional
   por nota específica marcada como FBA — *"Cancelamento bloqueado!^Esta e uma nota fiscal FBA
   (Fulfillment by Amazon).^Notas FBA nao podem ser canceladas.^Todo cancelamento deve ser feito pelo
   portal Amazon."* (`canc_dev.prg:199-204`, `NotaFba()`). Fonte: demanda `DMND0002177`.
3. Bloqueio de tipos de documento `XD`, `R2`, `{W8,J8,B8,K8,O8}` — *"Nao é permitido cancelar
   documento <tipo>"* (`canc_dev.prg:219-222`).
4. Se a filial é integrada a WMS/SAP (`_wmssapfil`), pergunta: *"Este cancelamento afeta o WMS, gerar
   cancelamento fiscal ? (s/n)"* — se recusado, aborta (`canc_dev.prg:225-231`).
5. Localiza o registro em `ERENT` batendo empresa/filial/documento/série/fornecedor/tipo; se
   travado por outro usuário: *"Registro em uso! Tente depois..."* (`canc_dev.prg:255-258`).
6. Roda `Consiste_Canc_Entrada()` (mesma função central descrita acima).
7. Verifica se o documento está dentro do mês fiscal fechado (`dt_lim` calculado a partir de
   `SPARAMTO.PFIS_MES/PFIS_ANO`).
8. Chama `Cancela_NF("E", chave)`; em sucesso, adicionalmente:
   - `Envia_MDe_ONR(erent->TChave_Nfe)` — envia evento de Manifestação do Destinatário (MDe) à
     SEFAZ para a chave da NF-e do fornecedor sendo tratada na devolução (`canc_dev.prg:329`).
   - `CancelaGiftCardVTEX()` — cancela vale-troca/gift card associado no VTEX (e-commerce), se
     aplicável (`canc_dev.prg:330`, Projeto "Plataforma i+5.0").
   - Se WMS integrado, recalcula carga efetiva via `wms_gera_efetiva_carga()`; falha ao localizar a
     nota no WMS: *"Nao foi encontrada a Nota Fiscal para o Cancelamento no WIS"* (`canc_dev.prg:341`).
   - Mensagem final: *"Documento cancelado com SUCESSO"* (`canc_dev.prg:351`); falha:
     *"Documento NAO foi cancelado !"* (`canc_dev.prg:297`).

### Regras de consistência específicas de entrada (`Consiste_Canc_Entrada`)
(`ganlib3.prg:16695-16869`) — além das regras já compartilhadas com saída (mês fechado, prazo de 24h
via as mesmas réguas `_PRAZONFECANCELA*`, contingência, "em processamento"):

- Documento já cancelado: `"Documento ja' cancelado..."` (16730).
- Para tipos de devolução `DV/DF/N2/MD/R2`: se a NF-e correspondente já está lançada em caixa
  (`TLOJMOV`): `"Esta NF-Dev. esta' lancada no CX.<nro> na Filial: <fil> Nao posso cancelar..."` (16792).
- Se a devolução tem processo de troca (`FTROCAS`/`FTROCAS_ORM`) com ordem de coleta (ORM) ainda não
  reconciliada (`rkeyped_tp`/`rkeynf_tp` preenchidos): `"Devolucao possui processo de NF TP, nao posso
  cancelar..."` (16845).
- Regra de "Regime Especial" (filiais SP/ES/Bloco K/X4): sem saldo de estoque suficiente para
  reverter o cancelamento na filial: `"Sem Saldo para cancelamento nesta Filial!"` (16853,
  `VerSaldoCancEntrada()`).
- Documento não encontrado: `"Documento nao encontrado"` (16859).

---

## Inutilização de numeração

Usada quando há **quebra de sequência de numeração** (ex.: número pulado por erro de sistema, nunca
efetivamente utilizado numa venda) — não se aplica a uma nota que já foi emitida/rejeitada, mas a uma
**faixa de números que nunca chegou a virar documento**.

### Fluxo (Monitor NFe → "3-Inutilizacao por faixa de numeracao de NFe/NFCe")
(`MonitorNfe_Inutiliza_Faixa`, `monitornfe.prg:2758-2988`)
1. Acesso restrito à régua `_FISCALST` ou usuário `master` (`monitornfe.prg:157-161`).
2. **Bloqueio FBA**: `NotaFBA(cFilial, cNota_Inicial, cSerie)` impede inutilização por faixa para
   filiais/documentos do faturamento Amazon FBA — *"Nao e permitido uso de notas do faturamento
   FBA"* (`monitornfe.prg:2804-2807`, `DMND0002177 - REQ07`).
3. Captura Filial, Documento Inicial/Final, Série Interna, tipo NF-(E) ou NFC-(e).
4. Validações: faixa inicial ≤ final; série deve bater com a série corrente do parâmetro
   (`SPARAMTO.PSERIE`/`PSERIE_NFC`); a faixa não pode ultrapassar o último número efetivamente
   emitido consultado via `ConsultaId("NOTAFISCAL"|"NFCE", filial)` — *"Sequencia de numeros e maior
   que ultimo numero de nota utilizado !"* (`monitornfe.prg:2830,2839`).
5. **Verificação de não-uso**: para cada número da faixa, confirma que **não existe** registro em
   `FRSAID` nem em `ERENT` com aquele número — *"A Documento fiscal ... ja foi utilizada, nao pode
   ser inutilizada !"* (`monitornfe.prg:2851,2856`). **Regra central**: só é possível inutilizar
   números que nunca viraram documento fiscal.
6. Justificativa obrigatória (mínimo 15 caracteres, mesma tela `tela_motivo_cancela_nfe`).
7. Duplo aviso de confirmação: *"Somente inutilize faixa de numeracao se tiver absoluta certeza"* +
   *"Confirma inutilizacao da faixa de notas fiscais ?"* (`monitornfe.prg:2875-2879`).
8. Monta o XML via `Gera_Nfe_Inutilizar(aNota={nIni,nFim}, motivo, ..., cFilial, série, lViaNDD)`.
9. Grava/atualiza registro em **`FINUTNFE`** (tabela dedicada de controle de inutilização por faixa,
   separada de `FR_NFE`), chave por `DbSetOrder(3)` na chave de inutilização (`cIdInutiliza`); se já
   existe e `STAT_INUT=='1'` (já inutilizada): *"Esta faixa de numeracao/serie/filial ja esta
   Inutilizada !"* (`monitornfe.prg:2914`). Campos gravados: `FILIAL, ANO, CNPJ, MODELO (55/65),
   SERIE, NF_INI, NF_FIM, USUARIO, STAT_INUT='0', DTENV_INUT, HRENV_INUT, CHAVE_INUT, MOTIVOINUT`
   (`monitornfe.prg:2962-2974`).
10. Envio via fila (mesma lógica de filas NDDigital/Neogrid do fluxo de emissão).
11. Mensagem final: *"Pedido de inutilizacao enviado !"* (`monitornfe.prg:2980`).

### Montagem do XML de inutilização
`Gera_Nfe_Inutilizar(cNota, cMotivo, aNota, cTipoNota, cFilial, cSerie, lViaNDD)`
(`ganlib3.prg:21003-21118`):
- Monta `<inutNFe><infInut><tpAmb><xServ>INUTILIZAR</xServ><cUF><ano><CNPJ><mod><serie><nNFIni>
  <nNFFin><xJust>`.
- Versão do schema: `"4.00"` para filiais já migradas ao layout NFe 4.0 (`NFe_V400()`), senão
  `"1.07"` (UF=41/PR dentro da janela `_DTFIMNFE1.10`) ou `"3.10"` (default).
- A chave de identificação da inutilização (`ID` do XML) segue o padrão
  `UF(2)+AAMM ou AA(2)+CNPJ(14)+MOD(2)+SERIE(3)+NNFIni(9)+NNFFin(9)` — comentário do autor:
  *"Como na inutilizacao a chave nao e uma chave de nfe valida nao tem como buscar no fr_nfe a
  atualizacao do envio sera feita quando chamar a rotina"* (`ganlib3.prg:21114-21115`) — confirma que
  o controle de status de inutilização vive em `FINUTNFE` e não em `FR_NFE` quando disparado por
  faixa (só é gravado em `FR_NFE` quando a inutilização é de uma nota "avulsa" via `Gera_Nfe(...,
  cTipoArquivo=3, ...)` chamada a partir do fluxo de uma nota específica — ver `GravaFR_Nfe` caso 3,
  `ganlib3.prg:25751-25758`).

### Inutilização de nota específica (via Monitor, opção "3-Inutilizacao" do browse)
Diferente da inutilização por faixa (para números nunca usados), esta opção existe para uma nota
específica já em `FR_NFE`, bloqueada quando `FR_NFE->STATUS` está em `{1,4,5,6,8}` (Autorizada,
Cancelada, Inutilizada, Contingência, Cancel.p/Subst. — só permite inutilizar nota **ainda não
processada/rejeitada**): *"Esta nota nao pode ser Inutilizada !"* + status atual
(`monitornfe.prg:1315-1318`), delegando a `NFE_Inutilizar()` **[função não lida em profundidade —
fora do orçamento desta análise; recomenda-se leitura complementar se a inutilização unitária for
prioridade]**.

---

## Correção de NF-e rejeitada/com problema

Três ferramentas distintas de correção foram identificadas, com escopos diferentes:

### `ajusta_nfe_tz.prg` — correção manual pontual, pré-autorização
Tela interativa (`Função ajusta_nfe_tz`, arquivo lido por inteiro). Acesso restrito à régua
`_FISCALST` — *"Voce nao possui acesso !"* (`ajusta_nfe_tz.prg:66`). Localiza a nota por
Filial+Número+Série e **trava explicitamente a edição se a nota já foi autorizada**:
```
If !empty(frsaid->protocolo)
   MyAlert("NFE JA FOI AUTORIZADA !!!")
   Loop
EndIf
```
(`ajusta_nfe_tz.prg:108-111`) — **regra central desta ferramenta**: só permite ajustar dados fiscais
de uma nota que a SEFAZ ainda não autorizou (útil para corrigir uma nota rejeitada antes de
reenviá-la). Oferece 3 opções: (1) editar campos tributários item a item via `DbEdit` sobre
`FRSCOMP` (CST, CFOP, base/valor ICMS, ICMS-ST, IPI) e recalcula os totais agregados de
`FRSAID` (`SICM, SSTBCICM, SSTICM, SBCICM`) a partir da soma dos itens; (2) editar as observações da
nota (`FRSOBS`); (3) reenviar (`Gera_Nfe("S", chave, 1)`) após confirmação
(`ajusta_nfe_tz.prg:171-173`).

### `corretor_nfe.prg` — processo (semi-)automático contínuo de triagem de rejeitadas
`Função Main` roda em loop controlado por parâmetro (`Corretor_NFE_Pausa()`), com trava de instância
única (`IsRunning("corretor_nfe.xhb")`) e email de alerta configurável (`_CORRETOR_NFE_EMAILS`).
A cada ciclo:
- Varre `FR_NFE` por `DbSetOrder(3)` com `cStatus:="2"` (Rejeitada) desde `Date()-20` (janela de 20
  dias) até hoje (`corretor_nfe.prg:79-94`).
- Exclui do processamento notas de serviço (`TIPODOC=="SR"`) e notas marcadas como
  "Servico Paralisado sem Previsao de Retorno" (`Função Exibe`, `corretor_nfe.prg:118-120`).
- Copia os candidatos para uma tabela temporária `fr_nfe_tmp` e chama `NFE_Copia_Registro(.T.)` para
  cada um — tela de edição completa de item/cabeçalho equivalente à do Monitor, permitindo correção
  manual de qualquer campo fiscal antes de regerar o XML via sua própria cópia local de
  `Gera_Nfe_corretor()` (função paralela a `Gera_Nfe`, especializada para este fluxo de correção,
  `corretor_nfe.prg:941-1596`).
- Cria e usa `errosnfenew.dbf` (índice por `CHAVE`) para registrar erro/correção/se contabiliza.
  **[INFERÊNCIA]**: esta é uma ferramenta interativa de bancada operada por um analista fiscal
  (loop + `keyboard chr(13)` + `Corretor_NFE_Ajustes()`), não totalmente automática — precisa de
  intervenção humana para revisar/aprovar cada correção proposta.

### `nfe_corretor.prg` — correção 100% automática, escopo muito restrito, com auditoria completa
Daemon em `BackGround("SIM")`, roda em loop (`nTempo := Val(Regua("_CORRETOR_NFE_LOOP"))`), com
trava de instância única e pausa configurável por hora do dia (`_ESB_NEOGRID_PAUSA`). A cada
iteração:
```sql
SELECT sr_recno, ent_sai||keydoc_ori, chave_nf, NVL(ultimaobs,' ')
  FROM fr_nfe
 WHERE status=2 AND ent_sai='S' AND emissao>=TRUNC(SYSDATE)-20
   AND dtenv_canc IS NULL AND dtenv_inut IS NULL
```
(`nfe_corretor.prg:12-13`) — busca notas de **venda** rejeitadas nos últimos 20 dias, **sem**
cancelamento/inutilização em andamento. Para cada uma, o texto da rejeição (`ULTIMAOBS`, motivo
devolvido pela SEFAZ) é comparado contra **apenas duas frases conhecidas**:
- `"Total da BC ICMS difere do somatorio dos itens"`
- `"Total do ICMS difere do somatorio dos itens"`

Se bater com uma dessas duas, a correção é **100% automática**: apenas reenviar
(`Gera_nfe(ent_sai, keydoc, 1)`), presumindo que os totais serão recalculados corretamente na nova
geração do XML a partir dos valores de item já corrigidos por outro processo — grava em
`NFE_CORRETOR(chave_gan, chave_nfe, rejeicao, ajuste='recalculo totais', obs='Problem')`
(`nfe_corretor.prg:38-50`). **Qualquer outro motivo de rejeição não é corrigido automaticamente** —
é apenas registrado com `ajuste='Analisar', obs='Analisar'` para revisão manual
(`nfe_corretor.prg:52-54`). Isto é uma regra de negócio explícita e importante: **a auto-correção é
extremamente restrita por design**, evitando que o sistema tente "adivinhar" correções fiscais fora
desses dois casos validados.

Toda alteração feita por qualquer uma das rotinas locais de `Gera_Nfe_*_corretor`/correção é
registrada em auditoria via `GravaLogAlteracao(cTipo, cDocumento, cXmlOri, cXmlAlt)`
(`nfe_corretor.prg:2963-3023`): insere uma linha em `LOG_XML_NFE(ENT_SAI, KEYDOC_ORI, DATA_ALT,
HORA_ALT, LOGIN)` e grava o **XML original e o XML alterado inteiros** (campo CLOB, escrito em blocos
de até 32.000 bytes via `UPDATE ... SET XML_ORI = XML_ORI || :chunk`) — trilha de auditoria completa
"antes/depois" de cada correção automática ou manual de XML de NF-e. **Esta tabela `LOG_XML_NFE` é a
fonte de auditoria mais forte encontrada no domínio para correções fiscais e deveria ser preservada/
replicada em qualquer reimplementação por motivos de compliance.**

---

## Monitoramento e reprocessamento de NFs "presas"

### Menu do Monitor NFe (`monitornfe.prg` / `jrg_monitornfe.prg`)
Ambos os arquivos implementam a mesma tela (idêntica lista de funções — `jrg_monitornfe.prg` é uma
variante quase idêntica, ~2x mais linhas, que **embute uma cópia estática local de `Gera_Nfe`**
(`jrg_monitornfe.prg:3710`) ao invés de depender da versão de `ganlib3.prg`. **[Risco identificado]**:
como existem pelo menos 3 cópias divergentes de lógicas equivalentes a `Gera_Nfe`
(`ganlib3.prg`, cópia local em `jrg_monitornfe.prg`, cópia especializada `Gera_Nfe_corretor` em
`corretor_nfe.prg`, cópia local em `nfe_corretor.prg`), **correções de bug aplicadas em uma cópia
podem não se propagar às demais** — recomenda-se, na reimplementação Java, unificar esta lógica em um
único serviço, eliminando a duplicação.

Menu principal (`Monitor_Nfe()`, `monitornfe.prg:77-186`):
1. Consultas (por número, por chave, por status de emissão, por status de envio, por status de
   cancelamento, por status de inutilização).
2. Relatórios (Expedição-CD, Pendências-Suporte, Não Expedidas-SAC).
3. Inutilização por faixa (restrita à régua `_FISCALST`/master).
4. Reimpressão por faixa de numeração de NFe.
5. Relatório de monitoramento de importação XML-NFE.

Dentro da tela de consulta/browse (`NFE_Dbedit`), além de Cancelar/Inutilizar já descritos, há ações
de reprocessamento:
- **"4-Reenviar NF"**: reenvia uma nota individual à SEFAZ. Antes de reenviar, `NFE_ValidaReenvio()`
  (`monitornfe.prg:3156-3216`) determina automaticamente **que tipo de evento reenviar** com base no
  que está pendente: se `FR_NFE->DTENV_INUT` preenchido → reenviar como inutilização
  (`nTPNFE_INUTILIZACAO`, reaproveitando `motivoinut`); senão se `DTENV_CANC` preenchido → reenviar
  como cancelamento (`nTPNFE_CANCELAMENTO`, reaproveitando `motivocanc`); senão → reenviar como
  emissão normal. Só permite reenvio se `FR_NFE->STATUS` estiver em `{0,2,7}` (Aguardando Retorno,
  Rejeitada, Pendente Captura IMEI) — *"Esta nota nao pode ser reenviada a Sefaz !^Esta com Status
  ..."* caso contrário (`monitornfe.prg:3186-3213`). Para SAT/MFE (`ent_sai=="T"`), a validação
  reconsulta `FR_SAT.STATUS` em tempo real para confirmar que ainda está pendente antes de reenviar
  (`monitornfe.prg:3161-3178`).
- **"5-Reenviar Todas as NFs Rejeitadas"** e **"6-Reenviar Todas as NFs Aguard.Ret"**: operação em
  lote sobre o resultado filtrado corrente do browse, reenviando todas as notas com
  `STATUS='2'` ou `STATUS='0'` respectivamente, uma a uma, reaproveitando `NFE_ValidaReenvio()`
  (`monitornfe.prg:1431-1488`).
- **"9-Reenvio de Pagamento VFPe (MFE)"**: fluxo específico para reenviar o processo de pagamento por
  cartão vinculado a cupons MFE via `ApuraCartoes()`, restrito a documentos já autorizados
  (*"So e' permitido o reenvio do pagamento por esta opcao apenas para documentos Autorizados!"*) e
  emitidos via NDDigital (*"Permito reenvio do pagamento apenas para documentos emitido pela
  NDDigital!"*) (`monitornfe.prg:1588-1591`).

### `revisor_nfe.prg` — job em lote de detecção de "notas presas" (leitura completa)
Rotina batch (não interativa) executada periodicamente. Para cada filial em `SPARAMTO`:
1. **Detecta vendas sem registro correspondente em `FR_NFE`** (a NF existe em `FRSAID` mas nunca foi
   "colocada na fila" de emissão): grava log `"NFe nao localizada : ..."` e força
   `Gera_nfe("S"|"C", chave, nTPNFE_SAIDA, ..., lSemMsg=.T.)` para (re)enfileirar a emissão
   (`revisor_nfe.prg:79-126`). Mesma lógica aplicada a Notas Fiscais de Serviço (`FNFSERV`, filtro
   `FEMIT_NFE=1 AND ENVIADO=1`, linhas 172-234) e a Notas de Entrada (`ERENT`, filtro
   `TEMISINT=1 AND TSERIE<>"S2"`, linhas 241-321).
2. **Detecta cancelamentos "órfãos"** — achado importante e explícito para o escopo deste documento:
   nota com `FRSAID->SCANC = .T.` **mas** sem que `FR_NFE` tenha um `STAT_CANC` preenchido, **ou**
   com justificativa (`JUST_CANC`) menor que 15 caracteres, **e** sem inutilização em andamento:
   ```
   If frsaid->scanc=.t. .and. (Empty(fr_nfe->STAT_CANC) .or. len(fr_nfe->just_canc)<15) .and. Empty(fr_nfe->stat_inut)
      logtxt( "NFe Cancelada sem FR_NFE : ..." )
      fr_nfe->( Rec_Lock(.T.) )
      fr_nfe->STAT_CANC  := "2"
      fr_nfe->DTENV_CANC := date()
      fr_nfe->HRENV_CANC := time()
      fr_nfe->DTPRC_CANC := date()
      fr_nfe->HRPRC_CANC := time()
      fr_nfe->MOTIVOCANC := "MOTIVO DO CANCELAMENTO :" + fr_nfe->JUST_CANC
      fr_nfe->JUST_CANC  := "MOTIVO DO CANCELAMENTO :" + fr_nfe->JUST_CANC
      fr_nfe->( DBUnlock() )
      Gera_nfe(fr_nfe->ent_sai, AllTrim(FR_NFE->KEYDOC_ORI), nTPNFE_CANCELAMENTO, AllTrim(fr_nfe->motivocanc))
   EndIf
   ```
   (`revisor_nfe.prg:108-123`, idêntico para entrada em `revisor_nfe.prg:276-291` — comentário de
   origem: **`RITM0044085 - Nilson/Harold - 09-04-2024`**). Isso confirma que **o cancelamento local
   (`SCANC:=.T.`) e a transmissão do evento à SEFAZ são operações desacopladas** no GAN — é possível
   (e aconteceu em produção, a ponto de gerar este job corretivo) que uma nota fique marcada como
   cancelada internamente sem que o evento de cancelamento tenha sido efetivamente enviado/registrado
   para a SEFAZ, exigindo este job de reconciliação para fechar a lacuna. **[🔴 ponto de atenção para
   a reimplementação: o novo sistema deveria idealmente tornar essas duas operações atômicas ou, na
   falta disso, replicar mecanismo de reconciliação equivalente]**.
3. **Notificação de pendência de captura de IMEI**: para toda nota com `FR_NFE.STATUS='7'` e
   `EMISSAO < Date()` (pendente há mais de um dia), envia e-mail/netmail para o grupo `GER_LOJA` da
   filial com a lista de notas pendentes — corpo da mensagem literal: *"Existe Nota Fiscal pendente
   de Captura de IMEI de dias anteriores em sua Loja"* + *"Capture o quanto antes para que seja
   Aprovada na Sefaz atraves da tela de Baixa e Expedicao de Produto"* (`revisor_nfe.prg:381-397`).

### `cor_nfpend.prg` — reconciliação de pendência de expedição (leitura completa)
Job batch que **não trata comunicação com a SEFAZ diretamente**, mas mantém consistente a tabela
`EPEND` (produtos com nota fiscal pendente de embarque/corte de expedição) e as colunas de saldo
"pendente de NF" em `ESTOQ`/`ESTOQLOC`/`QLOC`. Regras centrais:
- Ignora notas emitidas há menos de 5 minutos (`ElapTime(frsaid->shrdoc, Time()) < "00:05:00"`) para
  não competir com o próprio fluxo de emissão em andamento (`cor_nfpend.prg:74-78`).
- Remove da pendência (`deleta_epend()`) itens cuja nota já foi expedida, cancelada, devolvida ou
  entrou em romaneio (`sdtsai`/`scanc`/`snfentr`/`sdtee`/`sromaneio` preenchidos) — exceto para notas
  de filiais com "Operador Logístico" (`fil_oplog`) que seguem regra própria
  (`cor_nfpend.prg:80-84`, projeto `DMND0001872`).
- Toda deleção de `EPEND` é opcionalmente auditada em `LOG_DELETA_EPEND` (programa, rotina, chave)
  quando a régua `_LOG_DELETA_EPEND="S"` (`cor_nfpend.prg:369-385`).
- Ao final, recalcula e corrige divergências nas colunas `NFPEND`/`LNFPEND` de `ESTOQ`/`ESTOQLOC`
  comparando com a soma real de `EPEND` por produto/filial/rua (`cor_nfpend.prg:301-352`).
- **[INFERÊNCIA]**: esta rotina é sobre consistência de **estoque reservado por pendência de
  faturamento/expedição**, não sobre o ciclo de vida do documento fiscal eletrônico em si — incluída
  aqui porque afeta indiretamente quando uma nota pode ser considerada "presa" (sem expedir) e é
  citada no escopo original da tarefa como "NF pendente".

---

## Arquivos investigados e considerados fora de escopo

- **`ss_gan_cortz.prg`** — "Corretor de Notas Fiscais do tipo TZ/T1" (`ss_gan_cortz.prg:44`):
  ferramenta interativa de correção manual de campos tributários item a item em `FRSCOMP`/`FRSAID`
  para um tipo específico de documento (TZ/T1). É uma ferramenta de correção de **dados fiscais**,
  análoga a `ajusta_nfe_tz.prg`, mas **não contém nenhuma chamada a `Gera_Nfe`, comunicação com
  SEFAZ, `FR_NFE` ou cancelamento/inutilização** nos primeiros blocos inspecionados. Fora do escopo
  "comunicação com SEFAZ / autorização / cancelamento / monitoramento" — pertence mais ao domínio de
  correção de cálculo tributário (ver `docs-claude/business-rules`, domínio de cadastros/fiscal, se
  existir um documento correspondente).
- **`ss_gan_gc_importa.prg`** — "GC_Importa": ferramenta de importação de uma lista de movimentos de
  crédito/saldo ("cutover") para uma tabela temporária local (`laStruc` com campos `CODLST, DATA,
  PRODUTO, HISTORICO, VR_PRODUTO, VR_FRETE, CR_ENTRADA, CR_SAIDA, CR_SALDO, ...`). Não há qualquer
  relação com NFe/SEFAZ nos trechos inspecionados (cabeçalho + estrutura de dados) — parece ser uma
  ferramenta de reconciliação financeira/contábil de "lista de crédito"/gift card ou saldo de cliente
  migrado de outro sistema. Fora de escopo.

---

## Resumo de pontos que exigem validação humana/fiscal antes de virar código

1. **🔴 Valor vigente do parâmetro `_PRAZONFECANCELA`** (prazo padrão de cancelamento em horas) e o
   **formato/valores exatos de `_PRAZONFECANCELAEXCE`** (exceções por UF) — devem ser extraídos do
   banco de produção, não assumidos como "24h fixas". (`ganlib3.prg:16529-16542`)
2. **🔴 Lista de usuários em `_PODECANLNFEHRS`** que podem cancelar NF-e **fora do prazo legal** —
   avaliar com a área fiscal/jurídica se esse bypass deve ser preservado, sob quais controles de
   auditoria, e se há obrigação de registro adicional (hoje não há log específico visível além do
   `MyAlert` suprimido). (`ganlib3.prg:16545-16547`)
3. **🔴 Dessincronia entre `FRSAID->SCANC` e o evento de cancelamento efetivamente enviado à SEFAZ** —
   confirmada em produção pelo próprio time (job `revisor_nfe.prg` criado especificamente para
   corrigir esse cenário, referência `RITM0044085`). Uma reimplementação deveria eliminar essa janela
   de inconsistência (idealmente tornando as duas operações transacionalmente atômicas) em vez de
   replicar o padrão "cancelar local + job de reconciliação". (`revisor_nfe.prg:108-123`)
4. **🟡 Mapeamento completo dos códigos de status/motivo retornados pela SEFAZ** (100/101/103, faixas
   de erro de cancelamento/inutilização) só foi encontrado em código **desativado e comentado**
   (`ler_retornonfe.prg`). O processamento real hoje ocorre fora do escopo `.prg` (integração
   Karaf/NDDigital/Neogrid) — recomenda-se obter e revisar esse código antes de reimplementar o
   tratamento de retorno da SEFAZ, pois o comportamento pode ter evoluído desde que o código legado
   foi escrito.
5. **🟡 Múltiplas cópias divergentes de `Gera_Nfe`** (`ganlib3.prg`, `jrg_monitornfe.prg`,
   `corretor_nfe.prg` como `Gera_Nfe_corretor`, `nfe_corretor.prg`) — risco de comportamento
   inconsistente entre telas/jobs que usam versões diferentes da mesma lógica; validar qual é a
   "fonte da verdade" atual em produção antes de decidir o que portar.
6. **🟡 Efeito completo de `Cancela_NF` sobre trocas (`FTROCAS`), reservas técnicas, comissões e
   WMS/SAP** não foi coberto linha a linha (função com ~5.800 linhas); os efeitos de estoque,
   financeiro (contas a receber) e SEFAZ foram confirmados e documentados, mas os demais subsistemas
   tocados pela função precisam de leitura complementar dedicada antes de uma reimplementação
   completa.
7. **🟢 Regras de bloqueio Amazon FBA** (não cancelar, não inutilizar por faixa) são recentes
   (`DMND0002177`, junho/2026) e bem localizadas — baixo risco, mas confirmar com o negócio se o
   "portal Amazon" é de fato a única via de cancelamento aceita para essas notas antes de portar como
   regra permanente.
