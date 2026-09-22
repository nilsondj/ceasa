# Fase 2 — Regras de Negócio: CRM/Marketing, Correios, Auditoria de Cliente, Cadastros
# Auxiliares, EDI-Frete e Normativos Internos

> Sub-tema "diverso" do domínio de dados já mapeado em
> [data-model/11-integracoes-externas-rh-diversos.md](../data-model/11-integracoes-externas-rh-diversos.md)
> (seções `EXTPESQ`, `FCORREIO`, `LOG_CLI`, `EDADOSINP`, `EFABRIC`, `FOPECEL`, `CTRLARQM`,
> `CARQNORMA`). Este documento reconstrói o **comportamento** (não apenas a estrutura) lendo o corpo
> das funções relevantes. Fontes lidas por inteiro: `agendaext.prg` (1571 linhas), `extdados.prg`
> (3266 linhas, função `main()` única cobrindo as linhas 7-3168), `interpartner.prg` (351 linhas),
> `gan_rgp.prg` (leitura profunda das rotinas `rg_1` a `rg_11`, ~2730 das 3013 linhas). Fontes
> gigantes tratadas por grep dirigido + leitura do trecho relevante: `gan_1.prg`, `gan_23f.prg`
> (FCORREIO), `api-customer.prg`, `ganlib4.prg`, `monitorlc.prg` (LOG_CLI), `caixa_lib.prg`,
> `ganlib3.prg` (EDADOSINP/GravaGY), `edi.prg` (EFABRIC), `imp_celular.prg`, `lib_m1.prg` (FOPECEL),
> `gan_5d.prg` (CTRLARQM, funções `F_ContaArqOcorrent`/`F_BuscaMovNotFis`), `painel_ocorren.prg`
> (CTRLARQM).
>
> A seção **EXTPESQ** já tinha análise técnica prévia validada em produção, consolidada em
> `docs-claude/appendix/_consolidado_analises_legadas.md` (linhas ~12800-13761). Os 4 bugs
> listados ali foram **confirmados linha a linha** nesta leitura e mais 4 problemas adicionais
> foram identificados (não cobertos pelo consolidado).

---

## 1. EXTPESQ — motor de extração de dados para pesquisas de marketing/CRM

### 1.1 Visão geral do fluxo

Duas rotinas cobrem o ciclo de vida completo:

1. **`agendaext.prg`** — tela interativa (`ExtracaoDados()`) onde um usuário do CEC (Centro de
   Encantamento do Cliente) cadastra uma "extração" (`EXTPESQ`), define os filtros e agenda uma
   `DT_AGENDA` para execução. Grava os filtros compostos (múltiplos valores, ex. várias UFs) na
   tabela de detalhe `DETEXTPESQ`, chaveada por `ID_PESQ+CAMPO+CHAVE` (`agendaext.prg:627-648`).
2. **`extdados.prg`** — job batch (`main(cDataExec)`) rodado para uma data específica, que localiza
   `EXTPESQ` com `STATUS="P"` e `DT_AGENDA=data`, marca como `"X"` (em execução)
   (`extdados.prg:86-95`), aplica todos os filtros linha a linha e gera um CSV de saída em
   `/home4/samba/cec/out/extdadosNNNNNNNNNN.csv`, marcando ao final `STATUS="E"` (executado) e
   disparando e-mail de notificação ao solicitante (`extdados.prg:3087-3121`).

O tipo de extração (`EXTPESQ->FTIPOPESQ`) determina qual fonte de dados é usada:

| `FTIPOPESQ` | Descrição na tela | Fonte de dados no batch |
|---|---|---|
| `P` | Notas de Faturamento — Produtos | `VMBASE` |
| `A` | Notas de Faturamento — Produtos e Serviços | `VMBASE` |
| `E` | Notas de Expedição — Produtos | `FRSAID`+`FRSCOMP` |
| `F` | Notas de Expedição — Produtos e Serviços | `FRSAID`+`FRSCOMP` **e também** `VMBASE` (passe adicional só de serviços, `extdados.prg:2177-2596`) |
| `S` | Apenas Serviços | `VMBASE` |
| `L` | Lista de Casamento | `LSTCOBS` |
| `O` | Ocorrências CRM | `CHAMADOCRM` |

(`agendaext.prg:374-380`, `extdados.prg:105,252,356,1356`)

Cada ano-calendário é varrido **duas vezes** (`nVezProc:=1 to 2`): a primeira sobre a base histórica
`SERCON` (anos anteriores) e a segunda sobre a base corrente (`extdados.prg:253-266,358-373`).

### 1.2 Bugs confirmados do consolidado `_consolidado_analises_legadas.md`

**Bug 1 — Canal de venda `"U"` nunca selecionável, vendas de automação descartadas silenciosamente.**
A tela (`agendaext.prg:421,438-442,593-597`) só oferece 5 canais marcáveis, mapeados para os
códigos `L` (Loja), `S` (Site), `T` (Televendas), `C` (Corporativo) e `A` (Lista de Casamento);
não existe checkbox para o código `"U"`. No motor de extração, toda venda cuja tabela de venda
começa com `"F7_FL_"` (convenção de tabelas de automação) recebe `cCanalVenda:="U"` com
`cDescCanalVda:="AUTOMACAO"` (comentário do código, incoerentemente, diz `// Corporativo`) e é
descartada porque `at(cCanalVenda, extpesq->fcanalvda)` nunca é `>0`
(`extdados.prg:414-416,430-433`; repetido nos blocos `VMBASE_LOC` `939-941,955-958`, `FRSAID_ORA`
`1427-1429,1443-1446` e no passe extra de serviços do tipo `F`, `2289-2291,2305-2308`). Toda venda
originada de tabela `F7_FL_*` é, portanto, **inelegível para qualquer pesquisa de CRM**,
independentemente dos filtros escolhidos pelo usuário.

**Bug 2 — Lógica invertida do filtro "Pesquisas Anteriores" quando ação=`"S"` (Listar).**
Confirmado em 5 pontos idênticos do arquivo (blocos `VMBASE_ORA` `extdados.prg:686-696`,
`VMBASE_LOC` `1229-1241`, `FRSAID_ORA` `1665-1675`, passe extra tipo F `2499-2509`). Trecho
representativo:
```
* Se eh para listar e esta dentro do periodo
*
if aPesquisas[nPosVet,1]="S" .and. aPesqCli[nPosPesq,2]>=aPesquisas[nPosVet,3] .and. aPesqCli[nPosPesq,2]<=aPesquisas[nPosVet,4]
   GravaDescarte(...,"Pesquisa anterior "+aPesqCli[nPosPesq,1]+" marcada Listar no periodo (regra S)")
   loop
endif
```
O comentário do próprio autor confirma a intenção ("Se eh para listar..."), mas a ação executada é
`loop` (descarta o registro) — idêntica ao ramo `"N"` (Não Listar) logo acima. Ou seja, configurar
"Listar somente quem já recebeu a pesquisa X" produz o resultado oposto: descarta quem recebeu X e
mantém quem não recebeu.

**Bug 3 — `FVF` (considerar Venda Futura) ignorado nos tipos E/F (Notas de Expedição).**
Confirmado por grep: as únicas 2 ocorrências de `extpesq->fvf` em todo o arquivo estão nos blocos
`VMBASE_ORA`/`VMBASE_LOC` (`extdados.prg:397,921`), usados pelos tipos `P/A/S`. O bloco
`FRSAID_ORA`/`FRSAID_LOC` (tipos `E/F`, linhas 1356-2176) não referencia `fvf` em nenhum ponto —
notas com `STIPDOC` `"VM"`, `"RM"`, `"R5"`, `"N3"`, `"W1"`, `"W5"` são incluídas incondicionalmente
mesmo quando o usuário desmarcou "Considerar venda futura" (o campo nem aparece na tela para os
tipos E/F — `agendaext.prg:451`, `valid ... when str(nOpExtracao,1)$"125"` — mas o dado gravado em
`EXTPESQ->FVF` de uma extração anterior do mesmo formulário permanece no registro e é simplesmente
não lido pelo motor).

**Bug 4 — Alias `FRSAID` pode estar posicionado em registro residual ao gravar `DTENTREGA`.**
Confirmado nos dois blocos `VMBASE_ORA`/`VMBASE_LOC` (tipos `P/A/S`): a busca da nota fiscal é feita
dentro de um `if` condicional —
```
frsaid->(dbsetorder(1))
if frsaid->(DbSeek(chave))
   cCodTra := frsaid->strans
   ...
   if frsaid->stipdoc $ "VF MF" .and. extpesq->fvf="N"
      GravaDescarte(...) ; loop
   endif
endif
```
(`extdados.prg:387-401` e `911-926`) — mas, mais adiante, **fora** desse `if`, o valor de
`DTENTREGA` é sempre lido do alias corrente sem checar se o `DbSeek` teve sucesso:
```
tmp->DTENTREGA with DtEntregaNf(Frsaid->stipdoc,Frsaid->semp,Frsaid->sfil,Frsaid->sped,Frsaid->stab)
```
(`extdados.prg:796` e `1342`). Se o `DbSeek` falhar (nota não localizada no índice — ordem 1 é
`EMP+FIL+NF+SERIE`), o Clipper/Harbour posiciona o cursor no próximo registro do índice (ou EOF),
não no registro anterior; os 5 campos lidos passam a pertencer a **outra nota fiscal qualquer**,
potencialmente de outro cliente, gravando uma `DTENTREGA` incorreta no CSV de saída. **Nos blocos
`FRSAID_ORA` (tipos E/F) esse bug não existe**: ali `DTENTREGA` é calculada a partir do hash de
retorno da própria query SQL (`DtEntregaNf(aLinFr['STIPDOC'], aLinFr['SEMP'], ...)`,
`extdados.prg:1771`), não de um alias físico reposicionável.

### 1.3 Problemas adicionais não cobertos pelo consolidado

**Bug 5 — Filtro "Pesquisas Anteriores" configurável na tela mas silenciosamente ignorado nas
extrações de Lista de Casamento (`L`) e Ocorrências CRM (`O`).** A tela permite configurar
`cFPesqAnt` tanto para Lista de Casamento (`agendaext.prg:490,496`) quanto para Ocorrências CRM
(`agendaext.prg:504,507`), e o valor é persistido em `DETEXTPESQ`. Porém, no motor de extração, o
array `aPesquisas` (junto com `aEstados`, `aCidades`, `aLinhas` etc.) só é populado dentro do bloco
`if at(extpesq->ftipopesq,"PSAEF")>0` (`extdados.prg:105,180-200`) — os ramos `elseif
at(extpesq->ftipopesq,"O")>0` (CRM, linha 2647) e `elseif at(extpesq->ftipopesq,"L")>0` (Lista de
Casamento, linha 2815) são blocos **completamente separados** que nunca leem `DETEXTPESQ` nem
verificam `aPesquisas`. Um usuário que configura "não enviar a Lista de Casamento para quem já
recebeu a pesquisa X" tem essa regra ignorada sem qualquer aviso.

**Bug 6 — Log de descarte (`GravaDescarte`) ausente no passe adicional de serviços do tipo `F`.**
O passe extra de `VMBASE` para capturar serviços em extrações "Notas de Expedição — Produtos e
Serviços" (`extdados.prg:2177-2596`, guardado por `If extpesq->ftipopesq = 'F'`) reaproveita
exatamente a mesma sequência de filtros dos demais blocos (canal, cliente, cidade, e-mail, tipo de
pessoa, CEP, estado, cidade, tipo de serviço, serviço, pesquisas anteriores), mas em **nenhum**
ponto chama `GravaDescarte()` — apenas `vmbase->(dbskip()); loop` (ex. linhas 2231-2233,
2306-2308, 2333-2335, 2409-2411). Diferentemente de todos os outros blocos do arquivo, os registros
de serviço descartados neste passe não deixam rastro no arquivo
`log/extdados_descartados_AAAAMMDD.log`, dificultando a auditoria/diagnóstico de "por que este
serviço não saiu na extração".

**Bug 7 — Mensagem de erro trocada ao reprovar Boletim Normativo (ver seção CARQNORMA) —
padrão semelhante de "mensagem copiada e não adaptada" também aparece aqui**: em
`TipoPesquisa()` (`agendaext.prg:1263-1270`) o rótulo de `cTipoPesq=="A"` é
`"Produtos e Servicos "`, mas na tela de tipos de extração (`agendaext.prg:374-380`) a opção `2`
(código `A`) é rotulada `"Notas de Faturamento - Produtos e Servicos"`; a função `TipoPesquisa()`
(usada na listagem de `ConsultaExtracao()`, linha 1340) não distingue entre as variantes
"Faturamento" (P/A) e "Expedição" (E/F) — ambas aparecem com o mesmo texto genérico
`"Produtos e Servicos"`/`"Produtos"` na tela de consulta, tornando impossível diferenciar
visualmente uma extração de Faturamento de uma de Expedição sem abrir o detalhe. [INFERÊNCIA
sobre o impacto prático — o código em si está correto, é uma limitação de UX/rastreabilidade].

**Bug 8 — Exclusão de `TPPESQREC` (tipo de pesquisa) não verifica vínculo em `EXTPESQ`, só em
`PESQREC` e `DETEXTPESQ`.** Ao excluir um tipo de pesquisa (`agendaext.prg:156-169`), o código
verifica se existe histórico de envio em `PESQREC` (`dbseek(tppesqrec->IdTipoPesq)`) ou uso como
filtro `FPESQANT` em `DETEXTPESQ`, mas **não verifica** se alguma extração ativa em `EXTPESQ`
(`FTIPOPESQ`) referencia esse tipo — na prática isso não colide porque `FTIPOPESQ` usa um domínio
fixo de letras (P/A/E/F/S/L/O) e não o código de `TPPESQREC`, então o risco real é baixo, mas o
comentário/nome do campo (`IdTipoPesq`) sugere uma relação mais ampla que não é integralmente
validada. [INFERÊNCIA].

### 1.4 Outras regras de negócio confirmadas

- **Reprocessamento por certificado "Entrega/Instala".** Antes de aplicar os filtros de tipo
  produto/serviço, o motor verifica se o produto vendido tem um serviço de Entrega/Instalação
  vinculado (`Produto_Elegivel_Servico(cCodProduto,"GB")` + `TemServicoVinculado("B",...)`); se
  sim, o registro passa a ser tratado como **serviço** (`lEhProduto:=.f.`) mesmo tendo sido vendido
  como produto, e o código do produto é substituído pelo código do serviço via `PRODSERV` (Oracle)
  ou `prodserv->(dbseek)` (local) (`extdados.prg:317-346`, repetido nos 3 outros blocos).
- **Consolidação por valor mínimo (`FVALORMIN="S"`).** Quando ativa, o arquivo de saída passa a ter
  **uma linha por cliente** (chave única `tmp->codcli`), acumulando `VRACUM` de todas as
  transações elegíveis; os campos de detalhe de transação (produto, NF, canal etc.) **não são
  gravados** nesse modo (`extdados.prg:718-726,770`) — ou seja, ativar "Consolidar Valor" produz
  um CSV estruturalmente diferente (menos colunas preenchidas) do que o modo padrão, sem qualquer
  aviso na tela sobre essa mudança de formato de saída.
- **Filtro de e-mail (`FCADEMAIL="S"`) para Pessoa Jurídica** primeiro tenta achar o e-mail do
  **contato do pedido** (`TABPEDCONTACT`+`CADCLICONTACT`) antes de cair para o e-mail cadastral
  genérico em `SCADGERC` (`extdados.prg:471-503`).
- **Encerramento automático de campanha de Lista de Casamento não existe no motor de extração** —
  a extração L lê diretamente `LSTCOBS` via `BDTC BETWEEN` o período informado
  (`extdados.prg:2971-2974`), sem qualquer relação com status/encerramento; o bloco antigo baseado
  em `BDTENCERRA` está comentado (`extdados.prg:2861,2973`), confirmando uma migração de critério
  de filtro (de "data de encerramento" para "data do casamento") registrada em comentário mas não
  documentada formalmente.
- **Upload de clientes pesquisados (`UpLoadPesq`)** processa arquivos CSV de
  `/home4/samba/cec/in/*.csv` linha a linha, valida cliente/tipo de pesquisa/data
  (`agendaext.prg:1463-1470`), e só após confirmação humana grava em `PESQREC`
  **ignorando duplicatas** (`if !pesqrec->(dbseek(...))`, linha 1538) — não há atualização, apenas
  inserção idempotente. Ao final, renomeia os arquivos `.csv` processados para `.ok`
  (`agendaext.prg:1554-1560`) — mas o `myrun("mv ...")` usa `cArq` (última variável do laço de
  leitura), não o nome de arquivo da linha específica sendo processada; como o laço externo já
  terminou, `cArq` é sempre o **último** arquivo do diretório, então se múltiplos arquivos `.csv`
  foram processados na mesma rodada, apenas o último é efetivamente renomeado — os demais
  permanecem com extensão `.csv` e **serão reprocessados/reincluídos na próxima execução**
  (idempotência salva o dado, mas o reprocessamento é desnecessário e mascara o problema).

---

## 2. FCORREIO — controle de objetos postais (SEDEX/PAC)

### 2.1 Pré-cadastro de faixas de objetos (`gan_1.prg`)

Um operador cadastra um intervalo `[nInicio, nFim]` de números de objeto postal, tipo (`STIPO`,
"S"=SEDEX regular / "E"=E-SEDEX) e validade, vinculados à filial corrente (`SFILOBJ:=fFir`)
(`gan_1.prg:16960-17027`). Regra de não duplicidade: se o número de sequência (`SNUMREG`) já existir
**para a mesma filial**, o cadastro só é aceito se o registro existente está "usado mas nunca
utilizado" (`snumdoc=0 .and. Empty(validade)`, permitindo apenas atualizar a validade) — caso
contrário a inclusão daquele número é pulada silenciosamente (`lFlag:=.f.`, sem alerta
individual, apenas o resultado agregado). Um comentário de código (`gan_1.prg:16991`, RFS5888)
registra explicitamente que **o mesmo número de objeto pode ser cadastrado em filiais
diferentes** — `SFILOBJ` funciona como parte lógica da chave, mas o índice físico (order 1) é
apenas `SNUMREG`, o que obriga a rotina a varrer manualmente todos os registros com aquele
`SNUMREG` procurando a filial certa (`gan_1.prg:16996-17014`).

### 2.2 Reserva de objeto para uma expedição (`gan_23f.prg`, tela "Ajustes Romaneio")

Para cada NF de um romaneio:
1. Determina o tipo de SEDEX (`cTipSedex`) por faixa de CEP de entrega em `FCEPSEDEX`, **exceto**
   se `FCPED_AT->TIPCORREIO` já tiver um valor explícito diferente de vazio/"0", que sobrepõe o
   cálculo automático (`gan_23f.prg:21806-21814`, regra `RF33/RN47`).
2. Busca o **objeto disponível mais antigo** da filial e tipo certos: `STIPO=cTipSedex AND
   SFILOBJ=filial AND SEMP=0 AND SNUMDOC=0`, ordenado por `SEMP, SNUMDOC, SFIL, SSERIE, SNUMREG`
   (Oracle) ou por sequência crescente do índice order 3 (legado) (`gan_23f.prg:21819-21845`).
3. Se encontrado, grava `SEMP/SFIL/SNUMDOC/SSERIE/SPESO/SVALOR/SROMANEIO/SDATA` — o objeto passa a
   estar "reservado" (`gan_23f.prg:21852-21862`).
4. Se **qualquer** NF do romaneio não conseguir objeto disponível (`lOk=.f.`), **todo o romaneio é
   revertido**: todos os objetos já reservados nesta rodada (`sromaneio=nNumRom AND sfil=cFil`)
   voltam a `SEMP=0/SFIL=""/SNUMDOC=0/SROMANEIO=0/...` (`gan_23f.prg:21879-21916`). No caminho
   Oracle, essa reversão é feita em **dois `Query()`/`commit()` separados** (um `DELETE` de
   registros com vínculo manual sem `SNUMREG`, seguido de um `UPDATE`) — não há transação atômica
   entre os dois comandos; uma falha entre o `DELETE` e o `UPDATE` pode deixar o romaneio em estado
   parcialmente revertido. [Ponto que exige validação humana].
5. Cancelamento manual de um objeto específico (opção "3" do menu de `gan_1.prg`) zera
   `SEMP/SFIL/SNUMDOC/SSERIE/SPESO/SVALOR/SDATA/SROMANEIO`, mas **não zera `SFILOBJ` nem
   `SNUMREG`** — o objeto permanece pré-cadastrado/reservado logicamente para a mesma filial
   (`gan_1.prg:17097-17111`).

### 2.3 Geração do arquivo de etiqueta e rastreamento

O arquivo de etiquetas (layout posicional fixo, campos como peso em gramas
`StrZero(fcorreio->sPeso*1000,5)`, número da NF, etc.) é gerado a partir dos objetos vinculados a um
romaneio (`gan_23f.prg:22200-22340`), usando `Max(SVALOR, parâmetro _ETQ_VAL_MIN_COR_SEDEX/CONV)`
como valor declarado mínimo conforme o tipo (E-SEDEX vs. convencional)
(`gan_23f.prg:22267-22276`). A integração de status/rastreamento com o site (`internet.prg`,
`libintegra.prg`, `send_status_web*.prg`) não foi lida em profundidade neste levantamento (fora do
escopo temporal desta rodada) — [INFERÊNCIA baseada no nome dos arquivos e no consolidado prévio: a
atualização de status é feita por job externo que consulta uma API dos Correios/portal e grava de
volta, mas o ponto exato de gravação em `FCORREIO` não foi confirmado linha a linha aqui].

### 2.4 Consumo de FCORREIO em relatórios de auditoria

`gan_1.prg:42972-43000` monta um relatório cruzando `FCORREIO` (valor declarado, peso) com
`FRSAID`/`FCPED_CP` (valor real da NF) por filial/período, permitindo detectar divergência entre o
valor declarado ao Correios e o valor da nota fiscal — usa order 6 (`SFILOBJ+DTOS(SDATA)`),
confirmando essa chave secundária do data-model.

---

## 3. LOG_CLI — auditoria de alterações de cadastro de cliente

### 3.1 Cobertura real: uso pontual, não sistemático

`LOG_CLI` **não é** um log central e obrigatório de todas as alterações de `SCADGER` — é escrito
apenas em pontos específicos onde o desenvolvedor decidiu explicitamente registrar:

| Fluxo | Arquivo | Campos logados | Gatilho |
|---|---|---|---|
| Bloqueio/Desbloqueio de cliente via API (CPF/CNPJ) | `api-customer.prg:1980-2150` (`ToggleCustomerBlock`, chamada por `postBlockCustomer`/`postUnBlockCustomer`) | `RBLOQ`, `RBLOQM`, `RSTATUS` | Toda chamada da API, um cliente por vez, **incondicionalmente** (não compara se o valor realmente muda) |
| Alteração de status de cliente Pessoa Jurídica | `ganlib4.prg:20535-20577` | `STATUS` + registro adicional `JUST.STATUS` com a justificativa digitada | Só quando `lJuridica .and. userlibcad(sen_nome)` e o novo status difere do anterior; exige justificativa com **mínimo de 10 caracteres** (`ganlib4.prg:20528`) |
| Atualização de dados de Lista de Casamento | `monitorlc.prg:855-999` | `RNOM`, `RTEL`, `RDTNASC` (para noivo e noiva separadamente) | Só quando o valor vindo da Lista de Casamento diverge do cadastro atual (log diferencial correto) |

Em contraste, as funções de mutação de cliente mais usadas da API REST (`api-customer.prg`) —
`postCustomer` (cadastro/alteração geral, linha 769), `postCustomerAddress` (endereço, linha 445) e
`postContacts` (contatos de PJ, linha 1305) — **não referenciam `LOG_CLI` em nenhum ponto** (grep
no arquivo inteiro só retorna ocorrências dentro de `ToggleCustomerBlock`). Ou seja, uma alteração
de nome, endereço, telefone ou e-mail feita via API **não gera nenhum registro de auditoria em
`LOG_CLI`** — só bloqueio/desbloqueio (API), mudança de status PJ (tela) e a sincronização específica
de Lista de Casamento têm rastro.

### 3.2 Bug: log de auditoria gravado antes da confirmação da mutação

Em `ToggleCustomerBlock` (`api-customer.prg:2088-2141`), a sequência por cliente é: (1) grava e
faz commit (`DbUnlock`) de **3 registros** em `LOG_CLI` (RBLOQ, RBLOQM, RSTATUS) informando o "de" e
"para"; **depois** (2) tenta `SCADGER->(rec_lock(.t.))` para efetivamente bloquear/desbloquear. Se o
`rec_lock` falhar (registro travado por outro processo), o código apenas adiciona uma mensagem de
erro ao array `aErro` (linha 2140) — mas **os 3 registros de `LOG_CLI` já foram gravados e
commitados**, afirmando uma alteração que na prática não ocorreu. Não há rollback/compensação do
log em caso de falha da mutação real.

### 3.3 Log não diferencial na API de bloqueio

Diferente de `monitorlc.prg` (que só grava quando o valor muda), `ToggleCustomerBlock` grava
sempre os 3 registros de log a cada chamada, mesmo bloqueando um cliente que já está bloqueado
(`LDE` e `LPARA` ficam iguais, ex. `"SIM"→"SIM"`) — gera ruído no histórico de auditoria sem
indicar uma mudança real de estado.

---

## 4. EDADOSINP — campanhas de marketing vinculadas a certificado de garantia/serviço

### 4.1 Ponto de escrita real: `GravaGY()` em `ganlib3.prg`, chamado por `caixa_lib.prg`

Ao vender ou cancelar um serviço do tipo `"Y"` (Suporte Digital/Garantia estendida — "GY") no PDV,
`caixa_lib.prg:15242-15271` chama `GravaGY(frserv->gcert, frserv->gcli, tipoPlano, gdtvengar,
Date(), status, marca, modelo, gdtvengar, gnf, gcods)` (`ganlib3.prg:2324`), que é quem efetivamente
grava `EDADOSINP`. **Correção ao data-model**: o campo `MNSU` (nomeado como se fosse "Número
Sequencial Único" de uma transação de pagamento) na prática **recebe `FRSERV->GCERT`** (o número do
certificado de garantia), não um NSU de cartão/TEF — confirmado tanto na chamada
(`caixa_lib.prg:15252`, comentário `//01) Numero Sequencia`) quanto no uso em
`caixa_lib.prg:27055` (`edadosinp->(DbSetOrder(1), DbSeek(Frserv->gcert))`, buscando por order 1
com o certificado, não com um NSU real). O nome do campo é enganoso.

### 4.2 Domínio de `MSTATUS` (parâmetro `cStatus` de `GravaGY`)

Confirmado em `ganlib3.prg:2333`: `F`=Venda Futura, `I`=Venda efetivada (VM/RM), `D`=Devolução de
Venda Futura, `C`=Devolução/Cancelamento de venda efetivada. Regra de inclusão
(`ganlib3.prg:2404-2421`): um novo registro só é criado (`DbAppend`) se `cStatus="I"` **e** a nota
fiscal correspondente for do tipo `"VM"`/`"RM"` (ou `GNF=999999`, venda "sem NF" — cortesia/demo);
caso contrário a inserção é abortada (`lEnv:=.f.`, comentário `//caso "RM"`, aparentemente pensado
para outro tipo de documento).

### 4.3 Regra de reenvio automático ao cancelar/expirar

Toda gravação em `EDADOSINP` (seja inclusão `I` ou nova venda futura `F`) zera explicitamente
`MDTENVIO`/`MHRENVIO` (`ganlib3.prg:2469-2470`). O batch `interpartner.prg` seleciona exatamente os
registros com esses dois campos vazios (`extdados`-like, order 5 = `DTOS(MDTENVIO)+MHRENVIO`,
`interpartner.prg:103-109`) — ou seja, **qualquer alteração de status do certificado (inclusive
cancelamento futuro) força o registro a ser reenviado à Inter Partner na próxima rodada do job**,
com o novo `MSTATUS`.

Além disso, `sCheckVigencia()` (`interpartner.prg:288-314`) roda antes de cada geração de arquivo e
expira automaticamente campanhas com `MSTATUS="I"` cujo `MTERMINO<=Date()`: seta `MSTATUS:="C"` e
**também zera `MDTENVIO`/`MHRENVIO`** — isto é, uma campanha que já havia sido enviada como "I"
(instalada/ativa) é reenviada como "C" (cancelada) automaticamente ao vencer a vigência, sem
qualquer ação humana. Registros com `MSTATUS$"FDC"` são ignorados nessa checagem de vigência
(`interpartner.prg:298`).

### 4.4 Formato e conteúdo do arquivo enviado

`GeraArquivo()` monta um arquivo texto de largura fixa (`.proc`, depois renomeado para `.env`
apesar do comentário do código dizer `.txt` — `interpartner.prg:48,282-283`, inconsistência
comentário/código) com um header de totais (inclusões/alterações/cancelamentos, classificados pelo
próprio `MSTATUS` gravado no registro: `"C"`→cancelamento, `"A"`→alteração, demais→inclusão,
`interpartner.prg:228`) seguido de uma linha por registro com 25 campos (nome, endereço, cidade,
telefone, datas de início/término, CPF/CNPJ, e-mail, marca/modelo, NF, filial, vendedor, linha de
produto etc.). Registros com `MSTATUS$"FD"` (venda futura/devolução de venda futura) são
explicitamente ignorados na geração do arquivo (`interpartner.prg:119-122`) — só chegam ao arquivo
quando efetivados (`I`) ou cancelados (`C`).

### 4.5 Rateio de crédito na devolução (uso em `caixa_lib.prg`)

Ao cancelar um serviço `"Y"` no PDV, o valor de crédito ao cliente é calculado por
`RateioCredito(edadosinp->Minicio, edadosinp->MTERMINO, Date(), nTotServ, 0.8537)`
(`caixa_lib.prg:27055-27062`) — usa as datas de vigência gravadas em `EDADOSINP`, não em `FRSERV`,
para o cálculo pro-rata; se o certificado não for encontrado em `EDADOSINP` (`DbSeek` falha), o
crédito **não é gerado** e um alerta é emitido (`"Edadosinp.dbf esta com erro ! CERTIFICADO ...
nao encontrado ! Nao gerou credito !"`, `caixa_lib.prg:27058`) — ou seja, `EDADOSINP` é fonte de
verdade operacional (não apenas um log de campanha) para o cálculo de estorno de serviços "Y".

---

## 5. EFABRIC — cadastro de fabricantes

Tabela simples (`FCOD`+`FNOM`+`FBLOQ`+`FUSER`), confirmada como lookup transversal código→nome de
fabricante. Em `edi.prg`, usada em pelo menos 2 pontos de montagem do arquivo EDI de estoque
(`edi.prg:2389-2390,2562-2563`): `efabric->(DbSeek(Left(Ediest->scod,2)))` /
`efabric->(DbSeek(Left(editot->ecod,2)))`, concatenando `AllTrim(efabric->fnom)` como campo
pipe-delimited (`'|'`) no arquivo de saída — confirma que o nome do fabricante no arquivo EDI é
resolvido dinamicamente a partir dos 2 primeiros caracteres do código do produto/serviço no momento
da exportação (não é um valor congelado no cadastro do produto).

---

## 6. FOPECEL — parametrização comercial de operadoras de celular

Confirmado uso em dois papéis distintos:

- **Validação de importação** (`imp_celular.prg:182,589`): antes de aceitar um registro de arquivo
  de vendas de celular, verifica `FOPECEL->(DbSeek(cOperadora))` — se a operadora não existir no
  cadastro, o registro é rejeitado (regra de integridade referencial aplicada em código, não em
  banco).
- **Cálculo de comissão/markdown** (`lib_m1.prg`): o mesmo cálculo `nMarkDownOper :=
  Round(FOPECEL->fmrgpos/100, 4)` (margem pós-pago dividida por 100) está **duplicado
  literalmente em 5 pontos do arquivo** (`lib_m1.prg:3951-3952, 4119-4120, 4306-4307, 4582-4583,
  4764-4765`), sempre a partir de `FOPECEL->(DbSetOrder(1), DbSeek(cOperadora))`. A duplicação
  sugere 5 variantes de fluxo de venda de celular (provavelmente pré-pago/pós-pago × diferentes
  telas/fluxos de caixa) que evoluíram de forma independente em vez de reaproveitar uma função
  comum — risco de inconsistência caso a regra de cálculo precise mudar (teria que ser replicada
  manualmente nos 5 pontos). [Ponto que exige validação humana antes da reescrita].

---

## 7. CTRLARQM/CTRLARQD — controle de arquivos de integração EDI-Frete

### 7.1 Esclarecimento do valor mágico `CODARQ`

Confirmado por uso: `CODARQ="00003"` identifica o arquivo de **ocorrências/rastreamento**
("ocorren") vindo das transportadoras; `CODARQ="00001"` identifica o arquivo de **notas fiscais**
("notfis") (`gan_5d.prg:55163,55288`). Existe uma tabela de detalhe não documentada no data-model,
**`CTRLARQD`**, relacionada 1:N a `CTRLARQM` por `CHAVE` (order 1), contendo `CODEVENTO` (código do
tipo de evento de rastreamento) e `DETALHE` (string posicional com dados da NF embutidos: CD nas
posições 44-45, número da NF nas posições 51-56, série nas posições 65-66 —
`gan_5d.prg:55219,55225-55227`).

Estrutura decodificada de `CTRLARQM->CHAVE` (26 posições, a partir do uso em
`gan_5d.prg:55318-55322`): posições 1-2 = CD/Filial, posição 3 = tipo de arquivo (1 caractere),
posições 4-9 = código da transportadora (6 caracteres — **diverge** do tipo inferido `C(7)` no
data-model para o campo físico `CODTRA`; a chave usa 6 posições, o campo populado pode ter 7 com
padding), posições 19-27 = número do romaneio.

### 7.2 `F_ContaArqOcorrent` — contabilização de ocorrências recebidas

Conta, para uma lista de NFs (`aDados`), quantos arquivos de ocorrência distintos (`CODARQ="00003"`)
foram recebidos referenciando aquela NF, via o detalhamento em `CTRLARQD` (`gan_5d.prg:55160-55260`).
Regras:
- **Filiais não habilitadas no parâmetro `_CD_EDIFRETE` são ignoradas** mesmo que tenham arquivo
  processado (`gan_5d.prg:55208-55211`).
- **Códigos de evento específicos são excluídos da contagem**: `OC501, OC502, OC503, OC504, OC505,
  OC507, OOK01, OOK02` (`gan_5d.prg:55219`) — não são considerados confirmações válidas de
  ocorrência sobre a NF (provavelmente eventos intermediários/informativos, não eventos de
  entrega/tracking definitivos). [INFERÊNCIA sobre o significado exato dos códigos — não há
  tabela de domínio localizada].
- **Deduplicação de chaves de `CTRLARQM`** via array auxiliar `aBugs` (`gan_5d.prg:55167,
  55188-55192`) — o próprio nome da variável (`aBugs`) sugere que o desenvolvedor identificou
  chaves duplicadas como uma anomalia/dado sujo a ser contornado em tempo de leitura, não corrigido
  na origem.

### 7.3 `F_BuscaMovNotFis` — reprocessamento

Ao montar a lista de movimentos do arquivo "00001" (notfis) para o painel, um registro marcado
`CtrlArqM->Reproc=.T.` **não substitui** a entrada original — em vez disso, localiza (por
CD+tipo+transportadora+romaneio, **não pela chave completa**) **todas** as entradas anteriores já
adicionadas ao array com a mesma combinação e marca cada uma delas como reprocessada (coluna 8="S",
usuário e data do reprocessamento, `gan_5d.prg:55314-55337`) — e, adicionalmente, se a própria data
do registro de reprocessamento estiver dentro do período pesquisado, ele **também** é adicionado
como uma nova entrada própria (`gan_5d.prg:55342-55352`, executado incondicionalmente após o bloco
de marcação). Isso pode gerar, no painel, tanto a marca "reprocessado" nas entradas antigas quanto
uma entrada adicional para o próprio arquivo de reprocessamento — comportamento que mistura
"anotação retroativa" com "novo evento" sem distinção visual clara. [Ponto que exige validação
humana].

### 7.4 Painel de visualização (`painel_ocorren.prg`)

Confirmado pelo cabeçalho do arquivo (`painel_ocorren.prg:1-11`): painel de acompanhamento da
importação do arquivo "OCORREN" vindo do sistema "MERCADOR" (TMS/integrador de transportadoras),
cruzando 4 tabelas — `CTRLEVE` (catálogo de eventos), `CTRLARQ` (cadastro de arquivos esperados,
tabela não coberta neste levantamento), `CTRLARQM` (arquivos efetivamente processados) e `CTRLARQD`
(ocorrências detalhadas dentro de cada arquivo) — organizado por mês/transportadora/CD.

---

## 8. CARQNORMA (CNORMA/BNORMA) — Circulares e Boletins Normativos

### 8.1 Confirmação: `CARQNORMA` é variável macro, não tabela física

Confirmado em `gan_rgp.prg:60-61,75-76,230,535`: `cArqNorma` é definida como `"cnorma"` ou
`"bnorma"` conforme o parâmetro `cTipoNorma` recebido pelo módulo, e todo o restante do código
acessa os dados exclusivamente via `&cArqNorma->campo` (macro-substituição). As duas tabelas físicas
`CNORMA` e `BNORMA` compartilham exatamente a mesma estrutura e o mesmo conjunto de rotinas —
`gan_rgp.prg` é literalmente o mesmo código executando sobre uma ou outra tabela dependendo do
parâmetro de entrada.

### 8.2 Máquina de estágios real: apenas 4 valores de `CESTAGIO`

Confirmado por grep exaustivo de todas as atribuições/comparações de `cestagio` no arquivo: o
domínio real é **`EL` → `EO` → `AT` → `AP`**, sem estágio adicional de "divulgada" (ver §8.5).

```
EL (Elaborada)  →  EO (Enviada p/ Excelência Operacional)  →  AT (Aguardando aprovadores Técnicos)  →  AP (Aprovada)
                                     ↑                                         │
                                     └──────────── reprovação (volta a EL) ────┘
```

- **EL → EO**: ao salvar uma norma nova ou uma edição, se o autor confirma "Confirma geração de
  correio para Sr. Orlando" (`gan_rgp.prg:397,440,978`), o estágio avança para `EO` e um e-mail é
  gerado via `ger_mail()` para o destinatário fixo `"ORLANDO"`.
- **EO → AT**: só pode ser feito pelo usuário cujo login é literalmente `"ORLANDO"` (variável
  `vsen_nome:="ORLANDO"`, `gan_rgp.prg:525`) **ou** por qualquer usuário listado no parâmetro de
  sistema `_excelencia` (`regua("_excelencia")`) — este é o papel de "Excelência Operacional"
  (menu `rg_3a`). Esse usuário escolhe de 1 a 7 aprovadores técnicos (`CAT1..CAT7`), em ordem
  obrigatória de preenchimento (só pode informar o aprovador N+1 se o aprovador N já estiver
  preenchido, `gan_rgp.prg:751,768,785,...`), e dispara e-mail individual para cada aprovador
  técnico não vazio (`gan_rgp.prg:903-973`).
- **AT → AP ou AT → EL**: qualquer um dos até 7 aprovadores técnicos vota (`S`/`N`) apenas no seu
  próprio campo (`get vs_apN valid vs_apN$"SN " when vs_atN=sen_nome`, `gan_rgp.prg:1291-1297`) —
  **os votos podem ocorrer em qualquer ordem**, não há cascata sequencial na aprovação em si (só na
  fase de *indicar quem são* os aprovadores). Ao reabrir a tela (`rg_3b`), o sistema recalcula o
  resultado agregado (`gan_rgp.prg:1322-1358`): começa assumindo `vs_aprov="S"`, e para cada
  aprovador não vazio, se ele votou `"N"` vira `"N"` (reprovação definitiva vence), se ainda não
  votou (`cap_i` vazio) vira `" "` (pendente). Se o resultado final for `"S"`, grava `CESTAGIO:="AP"`
  e envia e-mail ao autor e a "ORLANDO"; se `"N"`, volta a `CESTAGIO:="EL"` (reprovada, autor deve
  corrigir e reiniciar o ciclo).

### 8.3 Correção ao data-model: significado real de `CAT*`/`CAP*`/`CDT*`

O data-model havia marcado `CAT1..CAT7` como "provavelmente datas/status" por inferência. A leitura
do código confirma o oposto:
- **`CAT1..CAT7`** = **nome** do aprovador técnico (`vs_at1..vs_at7`, `gan_rgp.prg:861-864`).
- **`CAP1..CAP7`** = **flag de aprovação** (`" "`=pendente, `"S"`=aprovado, `"N"`=reprovado,
  `vs_ap1..vs_ap7`).
- **`CDT1..CDT7`** = data em que aquele aprovador técnico foi designado/votou (`vd_tec1..vd_tec7`).

### 8.4 Bugs confirmados no fluxo de aprovação

**Bug A — Voto pendente de um aprovador posterior pode mascarar reprovação anterior.** O laço de
recálculo (`gan_rgp.prg:1322-1358`) processa os 7 slots em sequência fixa 1→7. Se o aprovador 1
reprovar (`cap1="N"`) e o aprovador 2 ainda não tiver votado (`cap2` vazio), a segunda iteração do
`elseif !empty(cat2) .and. empty(cap2)` **reseta `vs_aprov` para `" "` (pendente)**, sobrescrevendo
a reprovação já registrada pelo aprovador 1 — porque a condição do `elseif` não verifica o valor
atual de `vs_aprov` antes de sobrescrever. Na prática, a norma só é efetivamente marcada `"N"` (e
volta para `EL`) se o **último** aprovador não-vazio da lista for quem reprovou (ou se todos os
posteriores já tiverem votado "S"); uma reprovação de um aprovador do meio da lista fica "escondida"
enquanto aprovadores seguintes não votarem.

**Bug B — Mensagem de reprovação sempre diz "Circular Normativa", mesmo para Boletim Normativo.**
`gan_rgp.prg:1398`:
```
msg(if(cTipoNorma="CN","Circular Normativa recusada status EL","Circular Normativa recusada status EL"))
```
Ambos os ramos do `if` têm o mesmo texto — copy-paste não adaptado para `cTipoNorma="BN"`.

**Bug C — Reset incompleto de aprovadores 6 e 7 ao liberar norma aprovada para nova edição.**
`rg_11` ("Autorizar Alteração CN/BN", `gan_rgp.prg:2622-2726`) permite reabrir uma norma já
aprovada para edição (incrementando a versão), limpando os campos de aprovação para o novo ciclo.
Porém o `replace` (`gan_rgp.prg:2700-2714`) só zera `CAT1..CAT5`, `CAP1..CAP5` e `CDT1..CDT5` —
**os slots 6 e 7 não são limpos**. Se uma norma usou 6 ou 7 aprovadores técnicos em um ciclo
anterior, reabri-la para edição deixa `CAT6`/`CAT7`/`CAP6`/`CAP7`/`CDT6`/`CDT7` com os dados do
ciclo anterior, o que pode interferir no recálculo de `vs_aprov` do novo ciclo de aprovação (ex.: um
aprovador 7 que já havia votado "S" no ciclo anterior aparece como "S" no novo ciclo sem ter
revisado a nova versão do texto).

**Bug D — Comparação de campo errado ao decidir se grava novas datas de vigência/divulgação.**
Em `rg_4` ("Inserir Datas", `gan_rgp.prg:1539-1545`):
```
if !empty(vd_div) .and. !empty(vd_vig) .and. ;
   vd_div#&cArqNorma->cdiv .and. vd_vig#&cArqNorma->cdiv
   lock()
   repl &cArqNorma->cvig with vd_vig, &cArqNorma->cdiv with vd_div
   unlock
endif
```
A segunda condição compara a nova data de **vigência** (`vd_vig`) contra o valor **antigo de
divulgação** (`cdiv`) em vez de contra o antigo de vigência (`cvig`). Como vigência e divulgação
normalmente têm valores diferentes, a condição quase sempre é verdadeira e mascara o efeito prático
do bug — mas o campo de comparação está objetivamente errado.

**Bug E — Restrição de edição a "ORLANDO" comentada/desativada na tela de datas.** Em `rg_4`
(`gan_rgp.prg:1517,1519`), os `GET` de `vd_div` e `vd_vig` têm a cláusula de restrição comentada:
`&&when sen_nome="ORLANDO"` (com `&&` de comentário, não `when` ativo) — ou seja, **qualquer**
usuário com acesso ao menu (não só Orlando/Excelência Operacional) pode alterar as datas de vigência
e divulgação de uma norma aguardando aprovação técnica (`CESTAGIO="AT"`), apesar do comentário no
código sugerir que deveria ser restrito.

### 8.5 "Divulgação" é um processo manual sem gate de sistema

Confirmado em `rg_6` ("Controle de Divulgação", `gan_rgp.prg:1752-1841`): após `CESTAGIO="AP"` e
com `CVIG`/`CDIV` preenchidos, a tela abre um campo memo livre (`CDIVULGA`, não documentado
anteriormente no data-model) com um cabeçalho fixo de texto ("Departamento/Loja, Gerente/Responsável,
Retorno em, Baixado por") que o operador **digita manualmente** — não há grid estruturado, não há
validação, e não existe nenhum 5º estágio de `CESTAGIO` para "divulgada"/"encerrada". Uma norma
aprovada permanece para sempre com `CESTAGIO="AP"`; o controle de quais lojas/departamentos já
tomaram ciência é inteiramente um texto livre sem qualquer garantia de integridade ou
rastreabilidade estruturada.

### 8.6 Outras regras confirmadas

- **Trava de edição por versão**: o título só é editável (`gan_rgp.prg:329`) se
  `(sen_nome=cuser .or. empty(cuser)) .and. cversao<2` — confirma a regra do data-model, mas
  restrita apenas ao campo Título; os demais campos (objetivo, texto) não têm essa trava aplicada
  da mesma forma.
- **Exceções por norma** (`CNS_EXC`) e histórico de alterações (`CNS_HIST`, gravado em `rg_11` ao
  reabrir uma norma `AP` para edição, preservando título/texto/datas da versão anterior antes de
  sobrescrever) não foram lidos em profundidade neste levantamento (fora do escopo temporal desta
  rodada).
- **Elevação de permissão por `MASTER`**: `rg_6` (Controle de Divulgação) permite acesso também a
  usuários com a flag global `MASTER`, além dos listados em `_desenv`/`_excelencia`
  (`gan_rgp.prg:1753`) — um padrão de bypass de permissão observado em outros módulos já
  documentados neste projeto.

---

## 9. Mensagens de erro/alerta citadas literalmente (índice de conferência rápida)

| Mensagem | Contexto | Fonte |
|---|---|---|
| "Por favor, selecione pelo menos um Canal de Venda!!!" | Nenhum canal marcado ao salvar extração P/A/E/F/S | `agendaext.prg:558` |
| "Pesquisa nao pode ser excluida!^Existe historico de envio vinculado a cliente(s) ..." | Exclusão de tipo de pesquisa com histórico em `PESQREC` | `agendaext.prg:158` |
| "Extracao nao pode ser modificada ...^Status: EXECUTADA/EM EXECUCAO/CANCELADA" | Tentativa de editar extração fora do status `P` | `agendaext.prg:321` |
| "Extracao nao pode ser cancelada!!!" | Cancelamento de extração com status diferente de `P` | `agendaext.prg:1369` |
| "Edadosinp.dbf esta com erro !;CERTIFICADO ... nao encontrado !; Nao gerou credito !" | Cancelamento de serviço "Y" sem registro correspondente em `EDADOSINP` | `caixa_lib.prg:27058` |
| "Nao foi possivel gerar o arquivo por nao haver etiquetas disponiveis." | Romaneio sem objetos postais suficientes; reversão da reserva | `gan_23f.prg:21917` |
| "Este numero ainda esta disponivel na filial ..." | Tentativa de cancelar objeto postal nunca utilizado | `gan_1.prg:17059` |
| "Este numero nao existe na filial ..." | Objeto postal buscado não pertence à filial corrente | `gan_1.prg:17069` |
| "Voce nao pode acessar esta rotina. Favor contatar o Sr. Orlando." | Acesso negado às rotinas de aprovação/autorização de normas sem estar em `_desenv`/`_excelencia` | `gan_rgp.prg:498,2625,1754` |
| "... nao pode alterar esta CN !" | Usuário diferente do autor tenta editar norma em elaboração | `gan_rgp.prg:298` |
| "Circular/Boletim Normativa(o) para analise e aprovacao." | E-mail automático ao avançar EL→EO ou EO→AT | `gan_rgp.prg:408,900` |
| "Circular Normativa aprovada status AP" / "Circular Normativa recusada status EL" | Resultado do recálculo de aprovação técnica (mensagem de BN incorreta, ver Bug B) | `gan_rgp.prg:1360,1398` |
| "... nao pode ser aprovada falta data de divulgacao ou vigencia !" | Tentativa de votar aprovação técnica sem `CVIG`/`CDIV` preenchidos | `gan_rgp.prg:1218` |

---

## 10. Pontos que exigem validação humana antes de reescrever em Java

1. **EXTPESQ — 4 bugs confirmados do consolidado** (canal "U" nunca selecionável; lógica invertida
   de "Pesquisas Anteriores" com ação "S"; `FVF` ignorado em E/F; `FRSAID` residual ao gravar
   `DTENTREGA`) — decidir se são regressões a corrigir na reescrita ou comportamento "estabelecido"
   que consumidores downstream já compensam manualmente (ex.: alguém já sabe que vendas de
   automação nunca aparecem e não reclama). Corrigir sem avisar pode mudar volumetria de campanhas
   já operacionalizadas.
2. **EXTPESQ — filtro "Pesquisas Anteriores" ignorado nos tipos L (Lista de Casamento) e O
   (Ocorrências CRM)** apesar de configurável na tela — confirmar se isso é aceito/conhecido pela
   área de negócio ou se é uma lacuna a corrigir.
3. **EXTPESQ — consolidação por valor mínimo (`FVALORMIN="S"`) muda silenciosamente o layout do
   CSV de saída** (várias colunas ficam vazias) — mapear explicitamente os dois formatos na
   reescrita, não tratar como um único layout.
4. **FCORREIO — reversão de reserva de objetos postais não é atômica no caminho Oracle** (DELETE +
   UPDATE em dois commits separados) — decidir se a reescrita precisa de transação real
   (provavelmente sim).
5. **LOG_CLI — cobertura de auditoria é parcial**: só bloqueio/desbloqueio via API, mudança de
   status de PJ, e sincronização de Lista de Casamento geram log; alterações de nome/endereço/
   e-mail/telefone via API REST (`postCustomer`, `postCustomerAddress`, `postContacts`) não geram
   nenhum registro. Decidir se a reescrita deve ampliar a cobertura de auditoria (LGPD pode exigir)
   ou manter o escopo atual.
6. **LOG_CLI — log gravado antes da confirmação da mutação em `ToggleCustomerBlock`** pode deixar
   registros de auditoria falsos quando a operação real falha — corrigir ordem (mutação primeiro,
   log depois, ou usar transação) na reescrita.
7. **EDADOSINP — campo `MNSU` na verdade armazena o certificado de garantia (`FRSERV->GCERT`), não
   um NSU de pagamento** — nome do campo é enganoso; usar nome correto no modelo Java.
8. **FOPECEL — cálculo de markdown de comissão duplicado em 5 pontos de `lib_m1.prg`** — consolidar
   em uma função única na reescrita, mas primeiro confirmar que as 5 instâncias são de fato
   idênticas em todos os fluxos (pré-pago/pós-pago/diferentes telas) e não têm nenhuma variação
   sutil não capturada neste levantamento superficial.
9. **CTRLARQD — significado exato dos códigos de evento excluídos da contagem** (`OC501..OC507,
   OOK01, OOK02`) não foi encontrado documentado em nenhuma tabela de domínio — confirmar com a
   área de logística/EDI antes de decidir se a reescrita deve tratá-los como "não conta" por regra
   fixa ou como enum configurável.
10. **CARQNORMA — 5 bugs no fluxo de aprovação** (voto pendente mascara reprovação anterior;
    mensagem de reprovação sempre diz "Circular Normativa"; reset incompleto de aprovadores 6/7 ao
    reabrir para edição; comparação de campo errada ao salvar datas; restrição a "ORLANDO"
    desativada na tela de datas) — o mais crítico para a integridade do processo é o primeiro
    (voto pendente mascarando reprovação), pois pode permitir que uma norma fique "presa" em `AT`
    sem refletir corretamente uma reprovação já registrada.
11. **CARQNORMA — usuário aprovador de "Excelência Operacional" é identificado por um login
    hardcoded (`"ORLANDO"`)** em vez de um parâmetro/papel configurável — mapear para um papel
    (role) explícito na reescrita, não para uma pessoa física.
12. **CARQNORMA — "divulgação" de uma norma aprovada é um campo memo de texto livre sem estrutura
    nem gate de sistema** — decidir se a reescrita deve formalizar esse controle (lista estruturada
    de destinatários/confirmações) ou manter como texto livre.
13. **CTRLARQM — reprocessamento em `F_BuscaMovNotFis` mistura "anotação retroativa" com "novo
    evento"** sem distinção visual clara no array retornado — validar com quem usa o painel hoje
    se esse comportamento é o esperado antes de definir o modelo de dados da reescrita.
