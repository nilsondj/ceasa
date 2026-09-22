# Regras de Negócio — Parâmetros Centrais do Sistema (SPARAMTO)

> Cobre o mesmo domínio já mapeado em dados na Fase 1
> ([data-model/10-precos-frete-parametros.md](../data-model/10-precos-frete-parametros.md#sparamto)):
> a tabela `SPARAMTO`, um registro por `PEMP+PFILIAL`, que concentra contadores de numeração
> fiscal/documental, séries fiscais, parâmetros de fechamento contábil/estoque e configuração
> de PDV/impressoras.
>
> Reconstruído lendo o corpo completo de `congela.prg` (176 linhas), as partes de
> `m1_conciliacao.prg` que tocam `SPARAMTO`, e — em `ganlib1-6.prg` — as funções que contêm os
> pontos de escrita (`sparamto->campo :=`, `REPLACE ... WITH`, `Rec_Lock`/`RLock`) localizados por
> grep, lidas por completo: `PegaId()` e `VerificaNovaSerieNF()`/`GetNewSerie()` em `ganlib2.prg`
> e `ganlib5.prg`, e a tela de manutenção `EST6_4` em `gan_1.prg`. Toda regra cita a fonte; o que
> foi deduzido sem confirmação direta no código está marcado **[INFERÊNCIA]**.

## Achado central: duas gerações de mecanismo de numeração convivem no mesmo código

O sistema está em processo (identificado, não datado com precisão, mas os comentários e RFS
citados vão de 2019 a 2026) de migração dos contadores de numeração de documento — que
originalmente viviam como campos numéricos dentro do registro `SPARAMTO` da filial (`PNF`,
`PDOCINT`, `PROMANEIO`, `PNFCE` etc.) — para **sequences nativas do Oracle** (`SQ_<TABELA>_<FILIAL>`).
Existem **duas funções distintas**, frequentemente confundidas por terem nomes parecidos:

- **`PegaId(cTabela,cFilial,pTabela,nEmpresa,lSemMsg,lDocNaoFiscal,lMovFin_MF)`** —
  `ganlib2.prg:10936-11903`. É a função que **efetivamente gera e reserva** um novo número
  (obtém o próximo valor e o consome). É chamada no momento de emitir o documento.
- **`ConsultaId(cTabela,cFilial,pTabela,lSemMsg)`** — `ganlib5.prg:19771-19842`. É **somente
  leitura** — não incrementa nada. Serve para *exibir* o valor atual do contador (última nota
  gerada, painel de monitoramento, telas de consulta). Quando o tipo de documento já está
  migrado para sequence Oracle, ela lê `ALL_SEQUENCES.LAST_NUMBER - 1` (o "-1" compensa o fato de
  Oracle sempre manter em cache/pré-alocado o próximo valor); quando ainda está no mecanismo
  antigo, lê diretamente o campo do registro posicionado de `SPARAMTO`.

Confundir as duas é um risco real de reimplementação: `ConsultaId` nunca deve ser usada para
"gerar" um número novo em Java — ela é idempotente/somente-leitura por design.

Fonte: `ganlib2.prg:10936-11903` (PegaId), `ganlib5.prg:19771-19842` (ConsultaId).

## A chave de migração: `regua("_SEQUENCES_INATIVAS")`

Ambas as funções consultam, para cada tipo de documento (`cTabela`, ex.: `"NOTAFISCAL"`,
`"DOCINT"`, `"NFCE"`, `"CUPON1".."CUPON9"`), o parâmetro de sistema
`regua("_SEQUENCES_INATIVAS")` — uma string (lista de nomes) mantida na tabela de parâmetros
genéricos `GANREGUA` (mecanismo `regua()`, comum a todo o sistema, não específico de SPARAMTO).

Regra: `IF at(cTabela, Regua("_SEQUENCES_INATIVAS")) = 0` (ou seja, o nome do tipo de documento
**não está** na lista de "sequences inativas") **→ usa o mecanismo NOVO** (Oracle `SEQUENCE`,
`SELECT SQ_<TABELA>_<FILIAL>.NEXTVAL FROM DUAL`). Se o nome **está** na lista → usa o mecanismo
**ANTIGO** (campo do registro de `SPARAMTO`, com `RLock()`/`REPLACE ... WITH`/`DbUnlock()`).

Ou seja: `_SEQUENCES_INATIVAS` é literalmente uma **chave de feature-flag de migração, por tipo
de documento e reversível em runtime** — um operador pode, sem deploy, "voltar" um tipo de
documento específico para o mecanismo antigo baseado em `SPARAMTO`, incluindo-o nessa lista.
Isso tem implicação direta para quem for reimplementar em Java: **não existe garantia estática
de que um tipo de documento sempre usa sequence Oracle** — o código precisa, em teoria, suportar
ambos os caminhos, a menos que se confirme com o time de negócio/DBA que a lista está e
permanecerá vazia em produção. **[Requer validação humana]**: consultar o valor atual de
`GANREGUA` para `_SEQUENCES_INATIVAS` em produção antes de decidir se o Java precisa replicar o
caminho legado.

Fonte: `ganlib2.prg:10951-10953,11000,11065,11123,11191,11294,11696`; `ganlib5.prg:19788`;
`ganlib5.prg:59929` (mesma checagem usada em `VerificaNovaSerieNF`).

## Status de migração por tipo de documento (levantado em `PegaId`, `Do Case`)

Levantamento tipo a tipo do `Do Case` de `PegaId()` (`ganlib2.prg:10996-11884`):

| Tipo (`cTabela`) | Campo legado em SPARAMTO | Tem caminho legado ainda no código? | Observação |
|---|---|---|---|
| `NOTAFISCAL` | `PNF` | Sim | Antes de gerar, sempre chama `VerificaNovaSerieNF()` (rotação de série). Limite legado: `pnf+1>999998` volta a 1. |
| `NFSERVICO` | `PNF_E` | Sim | Limite legado: `pnf_e+1>999999` volta a 1. |
| `NFS2` | `PNF_B` (ou `PNF` se filial `"55"`) | Sim | **Sem checagem de overflow nem chamada a `VerificaNovaSerieNF` no caminho legado** — incremento simples `pnf_b+1`, sem rollover. Possível gap herdado do legado. |
| `CUPON1`..`CUPON9` | `PCUPON1`..`PCUPON9` | Sim | Nome do campo montado dinamicamente (`"P"+cTabela`) e acessado via macro `&cCpo`. Limite legado 999999. |
| `DOCINT` | `PDOCINT` | Sim | Ver seção FREMCONT abaixo — overflow tem tratamento especial para filiais CD. Limite legado 999999999. |
| `NFCE` | `PNFCE` | Sim | Limite legado 999999. |
| `ROMANEIO` | `PROMANEIO` | **Não** — só existe o caminho por sequence Oracle no `PegaId` atual; se a sequence não existir, apenas mostra erro (não cai para `SPARAMTO`). | Overflow checado via `ConsultaId(...)>999999998` antes de puxar o `NEXTVAL`. |
| `PREROMANEIO` | `PPREROM` | **Não** (mesma observação) | Overflow checado via `ConsultaId(...)>999998`. |
| `EAN` | `PCODBARFS` | **Não** — direto a `SQ_EAN_00` | — |
| `NETMAIL` | `MMAIL` | **Não** — direto a `SQ_NETMAIL_00` | — |
| `SCADGER` / `SCADGERSITE` | `PNUMP` / `PNUMCC` + `PLETRAP`/`PLETRAS` | Parcial — a **parte numérica** é 100% Oracle (`SQ_SCADGERNEW_00`); a **letra-prefixo** ainda é rotacionada em `SPARAMTO->PLETRAP`/`PLETRAS` quando o número reinicia em 1. Ver seção própria. |
| `FCARPED` (pedido) | — | **Não** — `SQ_FCARPED_<pTabela>` | Chave por "pTabela" (tabela comercial), não por filial. |
| `BOLAUTO, BORDERO, DAV, DOCNAOFISCAL, DOCPONTE, LISTALC, MOVFIN_MCANC, MOVFIN_MF, NOTADEBITO, PACK, PDEVCOMP, PREVENDA, PREQ, RELDEP, SAT` | (campos antigos correspondentes, ex. `PNUM_DAV`, `PNUM_PVEN`, `PREQ`, `PRELDEP`) | **Não** — todos batem direto em `SQ_<TABELA>_<FILIAL>`, sem qualquer teste de `_SEQUENCES_INATIVAS`. | Isso implica que os campos legados `PNUM_DAV`, `PNUM_PVEN`, `PRELDEP`, `PREQ` do `SPARAMTO` (documentados no modelo de dados) **não são mais escritos por `PegaId` em nenhuma circunstância** — só permanecem no registro como resíduo histórico, a menos que outra rotina fora deste levantamento ainda os grave diretamente. `DOCNAOFISCAL` e `MOVFIN_MF` chamam `VerificaNovaSerieNF()` antes do `NEXTVAL` (rotação de série `PSERIE_DNF`/`PSERIE_MF`). |
| `NF_SER_XD` | — | **Não** — `SQ_NF_SER_XD_<FILIAL>` | — |
| `TRANSACAO` / `ID_INCOMM` | — | **Não** | Formato de saída `AAAA` + 9 dígitos zero-padded; é o único tipo para o qual `ExisteSequence()` **cria automaticamente** a sequence Oracle caso não exista (`CREATE SEQUENCE ... START WITH 1 INCREMENT BY 1 MAXVALUE 999999999 MINVALUE 0 NOCACHE CYCLE`), logando a criação em `erro_sustainurgente`. Para todos os outros tipos, ausência da sequence é tratada como **erro operacional** (log + mensagem ao usuário), não como "crie automaticamente". |
| `PEDCOMPRA` | — | **Não** | Reaproveita números de pedido "vagos" via tabela `pedido_vago` quando `GANREGUA._CONTINGENCIA_PEDCOM = "SIM"`. Ver seção própria. |
| `SCADGERLC` | — | **Não** | Formata resultado como `"I"+número(6 dígitos)`. |

**Conclusão prática**: dos contadores documentados no modelo de dados como "campos de
numeração" de `SPARAMTO`, apenas **`PNF`, `PNF_E`, `PNF_B`, `PCUPON1-9`, `PDOCINT`, `PNFCE`**
ainda têm, hoje, um caminho de código (ainda que condicional/feature-flag) que os escreve. Os
demais (`PROMANEIO`, `PPREROM`, `PRELDEP`, `PNUM_DAV`, `PNUM_PVEN`, `PREQ`, `PCODBARFS`, `MMAIL`,
`PNUMP`, `PNUMCC` — parte numérica) são, para efeito de geração de número, **campos mortos**:
continuam existindo na tabela e podem até ser lidos por relatórios antigos, mas quem gera o
próximo valor real é sempre uma sequence Oracle. **[INFERÊNCIA]** — não foi possível confirmar
se alguma rotina fora de `ganlib1-6.prg`, `congela.prg` e `m1_conciliacao.prg` ainda escreve
diretamente nesses campos; o escopo deste levantamento foi limitado a essas fontes.

Fonte: `ganlib2.prg:10996-11884` (Do Case completo de `PegaId`).

## Concorrência no mecanismo legado: `RLock()` como serialização pessimista

Em todo caminho legado (campo de `SPARAMTO`), o padrão é sempre o mesmo, dentro de um
`Do While .t.` que **espera indefinidamente** até conseguir o lock:

```
TB("sparamto")
Do While .t.
   If sparamto->( DbSetOrder(1), DbSeek(str(nEmpresa,1)+cFilial) )
      do while .t.
         if RLock()
            Replace <campo> with if(<campo>+1>MAX, 1, <campo>+1)
            xid := <campo>
            DbUnlock()
            exit
         endif
      EndDo
      Exit
   Else
      aviso(...,"Nao foi encontrado o registro dos parametros da filial "+cFilial+". Avise o CPD...")
   EndIf
EndDo
```

`RLock()` é um lock de registro exclusivo (via SQLRDD/Oracle por baixo, no ambiente já
migrado). **Isto é o que evita a race condition**: se dois processos tentam gerar um número ao
mesmo tempo para a mesma filial, o segundo fica bloqueado em `RLock()` até o primeiro liberar
(`DbUnlock()`), e como o `Replace` lê e escreve o campo *dentro* da janela de lock, não há
leitura suja nem incremento perdido — é bloqueio pessimista clássico por registro, não
otimista (não há verificação de versão/timestamp). Não há timeout visível no código lido: o
`do while .t.` sem `Inkey()`/pausa nem contador de tentativas pode, em tese, travar
indefinidamente se o lock nunca for liberado (processo trava sem `DbUnlock()`, por exemplo por
crash). **[INFERÊNCIA]** — não foi encontrado tratamento de timeout/detecção de lock órfão neste
trecho.

Não há "reset periódico" do contador em si — o único "reset" é o rollover automático ao atingir
o limite máximo do campo (ver seção seguinte) ou o rollover anual/mensal que a série de
documento eventualmente sofra por regra fiscal externa (não coberto por este arquivo).

Fonte: `ganlib2.prg:11029-11061` (NOTAFISCAL), `11095-11119` (NFSERVICO), `11151-11186` (NFS2),
`11214-11239` (CUPON), `11351-11415` (DOCINT), `11723-11752` (NFCE).

No mecanismo **novo** (sequence Oracle), a atomicidade vem do próprio objeto `SEQUENCE` do
banco (`NEXTVAL` é atômico por definição do Oracle) — não há `RLock` porque não é mais
necessário; a única leitura de `SPARAMTO` nesse caminho é para reposicionar o registro da filial
antes de eventualmente chamar `VerificaNovaSerieNF()` (que sim usa `Rec_Lock`, mas só grava
campos de série, não o contador). Fonte: `ganlib2.prg:10998-11024` e outros casos "migrados" da
tabela acima.

## Rotação automática de série fiscal ao esgotar o contador —
`VerificaNovaSerieNF()` / `GetNewSerie()`

Função central: `ganlib5.prg:59923-59979` (`VerificaNovaSerieNF`) e `ganlib5.prg:59982-60010+`
(`GetNewSerie`).

Regra de negócio: números de nota fiscal no Brasil não podem ser reaproveitados dentro da
mesma série. Como o contador físico (seja o campo `SPARAMTO` seja a sequence Oracle) tem um
teto de 6 dígitos (999.999), o sistema **detecta a proximidade do teto antes de emitir o
próximo documento** e, se necessário, troca automaticamente a letra/dígito de série
(`PSERIE`, `PSERIE_DNF`, `PSERIE_MF`) e o campo companheiro `PSERIENFE` (série usada no XML da
NFe), e — apenas no caminho legado — zera explicitamente o contador (`SPARAMTO->PNF := 0`).

Três variantes, conforme o parâmetro de chamada:

- **`lDocNaoFiscal`** (chamado para `DOCNAOFISCAL`): limite de checagem
  `ConsultaId("DOCNAOFISCAL",cFil)+1 > 999998`; se estourar, chama
  `GetNewSerie(SPARAMTO->PSERIE_DNF)` e grava o resultado de volta em `PSERIE_DNF`.
- **`lMovFin_MF`** (chamado para `MOVFIN_MF`): mesmo padrão sobre `PSERIE_MF`.
- **Caso normal (`NOTAFISCAL`)**: se o tipo estiver migrado (`lSequence == .t.`), checa
  `ConsultaId("NOTAFISCAL",cFil)+1 > 999998` e só troca `PSERIE`/`PSERIENFE` (não zera nada —
  a sequence Oracle segue seu próprio ciclo, definido como `NOCACHE CYCLE MAXVALUE 999999999
  MINVALUE 0` na criação). Se **não** migrado, checa diretamente `SPARAMTO->PNF + 1 > 999998` e,
  além de trocar `PSERIE`/`PSERIENFE`, **zera `SPARAMTO->PNF := 0` explicitamente**.

Lógica de rotação da letra de série, em `GetNewSerie(cSerie, lDocNaoFiscal, lMovFin_MF)`
(`ganlib5.prg:59982+`): se o último caractere da série é `"9"`, troca para `"A"` mantendo o
primeiro caractere; se é um dígito `>0`, incrementa esse dígito; senão, incrementa o caractere
(ASCII+1). Casos especiais fora dos ramos `lDocNaoFiscal`/`lMovFin_MF`: série `"UN"` vira
`"U1"`, série `"UM"` vira `"UO"` (mapeamento hardcoded, não algorítmico — motivo não documentado
no código). **[INFERÊNCIA]** — provavelmente séries reservadas/especiais de alguma filial ou
canal.

Todas as gravações usam `Rec_Lock(.t.)` / `DbUnLock()` simples (não é o loop de espera
infinita do contador — aqui é lock único, sem retry visível).

**Ponto notado como gap**: o tipo `NFS2` (ver tabela acima) **não** chama
`VerificaNovaSerieNF()` nem tem checagem de overflow no caminho legado — se `PNF_B` (ou `PNF`
para filial `"55"`) chegar a 999999, o incremento simples `pnf_b+1` não tem proteção
documentada neste trecho. **[Requer validação humana]** antes de decidir se o Java deve
replicar esse comportamento (sem proteção) ou corrigi-lo.

## Caso especial: overflow de Documento Interno em filiais CD — pool `FREMCONT`

Em `PegaId()`, tanto no caminho migrado quanto no legado, quando o contador de `DOCINT` está
perto do limite (`> 999999998` no caminho Oracle, `pdocint>999999998` no legado) o comportamento
depende da filial:

- Se a filial **não é** `"63"` nem `cCdSpCaj3()` (função em `libregime.prg:40`, retorna o código
  da filial "Caj3"/CD específico — **[INFERÊNCIA]** parece ser um CD alternativo/contingência,
  não confirmado o que "Caj3" significa por extenso): mostra
  `msg("Avise o Suporte Tecnico de TI sequencia de documento interno estourada, doc.NAO
  PROCESSADO!!!")` e **`Break`** — a operação é abortada, o documento não é processado.
- Se a filial **é** `"63"` ou `cCdSpCaj3()`: em vez de abortar, consome um número de uma tabela
  auxiliar `FREMCONT`, que parece ser um **pool pré-carregado de números reservados**: busca o
  primeiro registro com `USADO = " "` (não usado), tenta travar (`Rlock()`) em loop com
  `Inkey(0.1)` entre tentativas até conseguir ou esgotar os registros, marca `USADO := "S"` e usa
  `FREMCONT->REMITO` como o número do documento. Se não houver nenhum registro livre, mostra a
  mesma mensagem de erro e aborta.

Isto sugere fortemente **[INFERÊNCIA]** que para os CDs de maior volume (63/Caj3) existe um
processo batch externo (não coberto neste levantamento) que pré-popula `FREMCONT` com uma faixa
de números de documento interno reservados, como mitigação ao limite de 999.999.999 do contador
— ou como forma de coordenar numeração com um sistema externo. **[Requer validação humana]**:
confirmar com o time de negócio/CD a origem e o processo de carga de `FREMCONT` antes de decidir
como (ou se) replicar esse mecanismo em Java.

Fonte: `ganlib2.prg:11292-11415`.

## Caso especial: rotação de letras `PLETRAP`/`PLETRAS` (código de cliente SCADGER/SCADGERSITE)

Quando a parte numérica do código de cliente (gerada por sequence Oracle
`SQ_SCADGERNEW_00`/`SQ_SCADGER_00`) volta a `1` (ou seja, a sequence Oracle deu um ciclo
completo), o sistema roda a letra-prefixo do código do cliente, guardada em `SPARAMTO` (registro
da filial `"00"`, i.e. parâmetro único e global, não por filial): `PLETRAP` (letra "principal")
e `PLETRAS` (letra "secundária"). Duas cadeias de rotação distintas e **diferentes uma da
outra**, ambas hardcoded via `IIF` aninhados:

- Um bloco de código **comentado/morto** (`ganlib2.prg:11500-11569`, dentro de `/* ... */`)
  implementa uma rotação simples de 7 letras: `K→L→M→N→X→B→H→J→K`.
- O bloco **ativo** (`ganlib2.prg:11570-11664`) implementa uma rotação de 19 letras (pula
  `D,F,G,T,U,V` — provavelmente para evitar confusão visual/leitura, comum em identificadores
  gerados manualmente): `A→B→C→E→H→I→J→K→L→M→N→O→P→Q→R→S→W→X→Y→Z→A`. Quando `PLETRAS` chega em
  `"Z"`, ao invés de girar `PLETRAS` de novo, gira **`PLETRAP`** (a letra "principal") pela mesma
  sequência de 19 letras e reseta `PLETRAS := "A"`. Quando `PLETRAP` não está em `"Z"`, apenas
  `PLETRAS` gira.
- O código final montado é `PLETRAP + PLETRAS + StrZero(xid,5)` — ou seja, 2 letras + 5 dígitos.
  Há ainda um loop `lFim := !(ascadgertmp->(DBSEEK(xid))) .AND. EMPTY(QUERY("SELECT 1 FROM
  scadger WHERE rcod=?", {xid}))` que confere se o código gerado já não existe (em uma cópia
  temporária de `scadger` E na tabela real) antes de aceitar — proteção extra contra colisão,
  ainda que a sequence Oracle já devesse garantir unicidade da parte numérica.

O documento de modelo de dados já registra `PLETRACC` (não visto neste levantamento como
gravado — usado só para `SCADGERSITE`, comentado na parte morta acima, `/* Case
cTabela=="SCADGER" .or. cTabela=="SCADGERSITE" ... */`) com faixa válida "K,L,M,N" — mas o
código **ativo** hoje usa `PLETRAP`/`PLETRAS`, não `PLETRACC`, e a faixa de letras válidas é a de
19 letras acima, não "K,L,M,N". **[Requer validação humana]**: o comentário original do modelo
de dados (`PLETRACC` intervalo "K,L,M,N") parece descrever uma versão **anterior/legada** do
mecanismo que já não está em uso no bloco ativo — confirmar antes de portar.

Fonte: `ganlib2.prg:11500-11664`.

## Caso especial: reaproveitamento de números de pedido (`PEDCOMPRA` / `pedido_vago`)

Quando o tipo é `PEDCOMPRA` e o parâmetro de sistema `GANREGUA._CONTINGENCIA_PEDCOM = "SIM"`,
antes de aceitar o valor vindo da sequence Oracle o código verifica se esse número já está
"marcado como vago" (tabela `pedido_vago`); se **não** estiver vago, tenta reaproveitar o menor
número disponível na própria tabela `pedido_vago` (`ORDER BY pedido ASC FETCH FIRST 1 ROWS
ONLY`) e remove esse número da lista de vagos após uso; se o número da sequence **já é** um
vago, apenas o remove da lista (será usado normalmente). Isso implica a existência de outro
processo (fora do escopo lido) que **popula** `pedido_vago` — provavelmente pedidos cancelados
ou não confirmados que devolvem seu número ao pool, um padrão de "reciclagem de número" só ativo
sob controle explícito de parâmetro (`_CONTINGENCIA_PEDCOM`), sugerindo que é um modo de
contingência, não o comportamento padrão. **[Requer validação humana]**: confirmar o
comportamento padrão (flag ligado/desligado) em produção.

Fonte: `ganlib2.prg:11838-11858`.

## A tela central de manutenção — `EST6_4` (`gan_1.prg`)

A tela que efetivamente edita `SPARAMTO` interativamente (a "Manutenção de Parâmetros da
Filial" mencionada no escopo desta análise) é a `procedure EST6_4` em `gan_1.prg:12729-12790`,
acessada a partir do menu `EST6` (`gan_1.prg:12100-12251`, opção `"\<PARAMETROS"`, `opc1==4`).

### Controle de acesso — duplo gate

1. **Gate do menu** (`gan_1.prg:12166-12168`): para qualquer opção do menu `EST6`, incluindo
   `PARAMETROS`, o código chama `_ch := myhabilita("1",6,opc1)` — checagem de permissão
   genérica por perfil (módulo `"1"`, nível 1 = `6`, nível 2 = `opc1`), que consulta as tabelas
   `GANSAFEMOD`/`GANSAFETY` (perfil × módulo × nível de acesso: `V`=visualizar→1, `I`=incluir→2,
   `C`=consultar→3, conforme `CASE` em `ganlib1.prg:41961-41966`). A opção só prossegue se
   `_ch>0` **OU** se `opc1=13` (uma opção específica, liberada para todos — não é `PARAMETROS`)
   **OU** se o usuário pertence ao grupo `regua("_desenv")` (desenvolvimento — bypassa qualquer
   perfil). Caso contrário: `myalert("Opcao nao autorizado na sua senha...")`.
2. **Gate específico dentro de `EST6_4`** (`gan_1.prg:12730`):
   `IF myat(sen_nome,_desenv+_suporte)>0 .and. use_sparam()`. Isto é um **segundo controle,
   hardcoded**, independente do perfil `GANSAFEMOD`/`GANSAFETY`: mesmo que o perfil do usuário
   libere o item de menu `PARAMETROS`, só quem pertence às regras (`regua()`) `_desenv`
   (desenvolvimento) ou `_suporte` (suporte técnico) consegue efetivamente abrir a tela de
   edição de `SPARAMTO`. Não há mensagem de erro explícita para esse gate — se a condição falhar
   a tela simplesmente não abre nada (função retorna sem executar o corpo do `IF`).

**Conclusão de negócio**: alteração de parâmetros de sistema em `SPARAMTO` — incluindo
contadores fiscais quando ainda no modo legado — está restrita, na prática, à equipe de TI
(desenvolvimento/suporte), não a qualquer usuário com acesso à tela de cadastros gerais.
`use_sparam()` (`ganlib1.prg:44570-44580`) em si não é um controle de acesso — apenas
reposiciona o cursor no registro de `SPARAMTO` da filial corrente (`nfir`/`ffir`) e sempre
retorna `.T.`.

Fonte: `gan_1.prg:12100-12251` (menu EST6), `gan_1.prg:12729-12790` (EST6_4),
`ganlib1.prg:41921-41990` (myhabilita), `ganlib1.prg:44570-44580` (use_sparam).

### Risco operacional: lock de registro inteiro durante a edição manual

Assim que a tela abre, o código faz `SELE SPARAMTO` seguido de `IF rec_lock()` — um lock
exclusivo do registro da filial **que permanece ativo durante toda a interação do operador com
a tela** (até o `READ` no fim ser concluído e `My_DbUnLockAll()` ser chamado,
`gan_1.prg:12785`). O próprio código exibe um aviso ao operador sobre isso:

> `"L I B E R E o mais rapido possivel, o travamento inibe todo o GAN..."` (`gan_1.prg:12735`)

Esse texto é uma confissão explícita, no próprio código, de um risco de disponibilidade: como
praticamente toda emissão fiscal ainda no mecanismo legado (e mesmo o mecanismo migrado, que
reabre `SPARAMTO` para reposicionar/checar série) faz `dbSeek`/leitura no registro de
`SPARAMTO` da filial, manter esse registro travado por um operador com a tela aberta pode
**bloquear toda a operação fiscal daquela filial** (na prática, com o mecanismo de contadores já
majoritariamente migrado para sequence Oracle, o impacto real hoje é provavelmente menor do que
quando o comentário foi escrito, mas o lock em si continua acontecendo). **É um padrão que não
deve ser replicado em Java**: qualquer tela administrativa de edição de parâmetros deve usar
uma transação curta (ler → validar → gravar em uma única operação), nunca manter um lock aberto
enquanto aguarda input humano em tela. **[Requer validação humana]** apenas para confirmar o
impacto real observado em produção hoje (com quanto do mecanismo já migrado).

Fonte: `gan_1.prg:12729-12790`.

### Campos ainda editáveis via tela vs. campos agora somente-leitura

Comparando o código ativo com os comentários deixados no próprio arquivo (`//get PNF pict
'999999' VALID PNF>=0` etc., preservados como comentário ao lado da linha ativa), fica claro
que os campos de **contador de numeração** deixaram de ser `GET` (editáveis) e viraram apenas
`SAY` com o valor obtido de `ConsultaId()` — ou seja, a própria tela de manutenção não permite
mais editar diretamente `PDOCINT`, `PACK` (Packlist), `PNF`, `PREQ`, `PNF_B` (rotulado "NF. 3"),
`PNFSERVICO`("NF. 6") por aqui; eles são **somente exibidos**. Ainda são editáveis via `GET`
nesta tela:

- `PORDER` (sequência numérica de Ordem de Compra) — sem gate adicional de perfil, qualquer um
  que chegou até aqui pode editar.
- `PFECH_M`/`PFECH_A` (mês/ano de fechamento contábil) — validação simples de faixa
  (`PFECH_M>0 .and. PFECH_M<13`; `PFECH_A>1993`).
- `PM_PLAN`/`PA_PLAN` (mês/ano de planejamento de compras — **campos não documentados
  anteriormente** no modelo de dados de SPARAMTO).
- `PQMIN` (quantidade mínima para emissão de Ordem de Compra — também não documentado
  anteriormente).
- `PUSERD1`..`PUSERD4` livres; `PUSERD5` com `VALID AT(" ",left(PUSERD5,2))==0` (não pode ter
  espaço nos 2 primeiros caracteres) — chaves de utilização por nível, propósito exato não
  detalhado no código lido.
- `C1`/`PDOCRE` (Documentos de Registro de Entradas) — usa uma máscara customizada de 20 pares
  de 2 caracteres (`'@S14!! !! !! !! ...'`), com validação de não-vazio; o valor digitado é
  recompactado (`STRTRAN` remove espaços, repadding) antes de gravar em `PDOCRE`.
- `PNF_A`, `PNF_C`, `PNF_D` (campos adicionais de numeração de NF, **não documentados
  anteriormente** — aparentemente variantes/reservas paralelas a `PNF`/`PNF_B`/`PNF_E`, sem
  uso identificado em `PegaId`/`ConsultaId` neste levantamento) e `PNFEMIT`, `PNFEMIT_A..E` —
  estes últimos só editáveis **quando `myat(sen_nome,_desenv)>0`** (i.e. mesmo dentro da tela já
  restrita a `_desenv+_suporte`, editar os contadores de "nota já emitida" exige especificamente
  estar no grupo `_desenv`, não bastando `_suporte`).
- `PIMP_1`..`PIMP_6` (impressoras) — sem gate adicional.

**[Requer validação humana]**: `PM_PLAN`, `PA_PLAN`, `PQMIN`, `PNF_A`, `PNF_C`, `PNF_D` não
constavam do levantamento anterior do modelo de dados (`data-model/10-precos-frete-parametros.md`)
— vale atualizar aquele documento e confirmar o propósito exato de `PNF_A/C/D` com o time de
negócio antes de decidir se são necessários no sistema novo.

Fonte: `gan_1.prg:12729-12790`.

### `EST6_3` — outro exemplo do padrão de controle "MASTER"

Vizinha de `EST6_4`, a rotina `EST6_3` (cadastro de consórcios, `gan_1.prg:12718-12726`) ilustra
outro padrão de controle de acesso usado no mesmo módulo: `IF tb("cconsor") ... get nad pict
"!"` com a mensagem condicional `if(master,'Proceder rotina F3...','lamento somente o MASTER
pode acessa-la...')` — ou seja, a variável global `master` (flag de superusuário, não específico
de SPARAMTO) é checada e, se falsa, a rotina exibe a mensagem mas não impede de fato a
navegação (não há `Return` explícito baseado nisso, é apenas texto informativo na mesma linha
do `GET`) — **[INFERÊNCIA]**: comportamento de UI antigo onde a real trava provavelmente estava
em outro nível (talvez o próprio `tb("cconsor")` ou validação do campo `nad`), não totalmente
elucidado neste trecho; citado aqui apenas como evidência do padrão geral de controle "MASTER"
usado ao redor da mesma tela de parâmetros, não como regra de SPARAMTO em si.

Fonte: `gan_1.prg:12718-12726`.

## `congela.prg` — rotina de travamento de emissão de notas: **desativada em produção**

Achado de maior impacto neste levantamento: a rotina inteira está morta.

`Function congela()` (`congela.prg:84-176`) é a tela interativa de "travar"/"destravar" o spool
de impressão de notas fiscais da filial (usa `SPARAMTO->PCONG` e `SPARAMTO->PNFEMIT`). Logo
após abrir sessão/autenticar o usuário, a **segunda linha executável da função** é:

```
Myalert("Rotina Desativada")
break
```

(`congela.prg:95-96`) — ou seja, **toda a lógica abaixo dessas duas linhas (autenticação,
exibição de status, travar, destravar, log) é código morto**: nunca é alcançada em uma execução
normal da função, porque o `break` interrompe a rotina imediatamente após o alerta. Não há
nenhuma outra chamada a `congela()` em nenhum outro `.prg` do escopo pesquisado (grep confirma
uma única ocorrência do nome, a própria declaração da função).

A função `Function imprnfprt2()` (`congela.prg:21-81`, que faz o loop de impressão física das
notas represadas, avançando `SPARAMTO->PNFEMIT` uma a uma com `Rec_Lock`/`DbCommit`/`DbUnlock`)
**só é chamada de dentro de `congela()`** (duas vezes, linhas 138 e 160) — e como `congela()` é
inalcançável, `imprnfprt2()` também é, na prática, código morto hoje, mesmo continuando
sintaticamente correto e "funcional" se alguém a chamasse manualmente.

**O que a rotina fazia, quando ativa** (para referência, caso a reimplementação precise decidir
se recria a funcionalidade):
- Trava (`congela()`, ramo "travar"): se `PNFEMIT<>0 .and. PCONG=0`, pergunta
  `"Deseja realmente travar o spool de impressao ?"`; se confirmado, faz
  `PCONG := PNFEMIT` e `PNFEMIT := 0` (ou seja, "congela" guardando o último nº impresso em
  `PCONG` e zera o contador de impressão ativo, efetivamente interrompendo a impressão
  automática de novas notas — o loop de impressão em `imprnfprt2()` compara contra `PNF`/`PNFEMIT`
  para decidir se há nota nova a imprimir).
- Destrava (ramo "destravar"): se `PNFEMIT=0 .and. PCONG>0`, pergunta
  `"Deseja realmente destravar o spool de impressao ?"`; se confirmado, faz
  `PNFEMIT := PCONG` e `PCONG := 0` (restaura o contador de impressão a partir do valor
  congelado).
- Todo acesso é logado (usuário, filial, PNF/PNFEMIT/PCONG antes e depois) em arquivo texto via
  `Logtxt(cLog,"sparamto")`.
- Acesso à função em si exige autenticação adicional via `SessionSecurity():New()` +
  `GetAuthentication()` (senha do usuário, não apenas estar logado no GAN) — e, se o usuário
  pertence a `regua("_adm_itaparica")+regua("_desenv")`, pode escolher a filial manualmente
  (`Digite a filial desejada (...)`); senão, usa a filial do próprio usuário
  (`gansenha->sfilial`).

Fonte: `congela.prg:1-176` (arquivo lido por completo).

## `PCONG` — campo hoje órfão (nenhum código ativo o escreve)

Consequência direta do achado acima: foi feito um levantamento de **todos** os pontos do
código-fonte (`.prg` da raiz) que tocam `PCONG`, e nenhum caminho ativo grava nele:

- `congela.prg` — escreve `PCONG`, mas é código morto (ver acima).
- `reimp_nf.prg` (rotina "REIMPRESSAO NF'S NOS CD'S", que também editava `PCONG` via
  `replace pcong with n1` em `reimp_nf.prg:69`) — **também está desativada**: logo após montar a
  tela, o código executa `MyAlert("Rotina foi desabilitada !")` seguido de `quit`
  (`reimp_nf.prg:27-28`), tornando inalcançável todo o `do while .t.` que contém a gravação de
  `PCONG` (linha 69) e o `append` no log `reimp_nf` (tabela de auditoria dessa reimpressão,
  linhas 71-81).
- `atrasocd.prg` — **lê** `PCONG` (via SQL direto ou `sparamto->pcong`, dependendo se a tabela
  já está no Oracle) apenas para exibir informativamente quantas notas faltam imprimir; o
  próprio código tem a gravação **comentada** (`atrasocd.prg:129-135`: bloco `// zera o
  sparamto->pcong ... // sele sparamto // If RLock() ... // Repl pcong with 0 ...`) — ou seja, a
  intenção original de zerar `PCONG` ao final do processo de geração de scripts de reimpressão
  foi desativada deliberadamente, mas o comentário explicando o motivo
  (`"para garantir que usuario nao descongele a impressao durante a impressao dos lotes"`)
  permanece, sugerindo que a decisão de comentar foi posterior à escrita original — **[requer
  validação humana]** sobre por que foi comentado.
- `gan_1.prg` (`EST6_4`, linha 12775-12777) — apenas **exibe** `"Impressao travada na nf
  "+str(pcong,6)` se `pcong>0`; não há `GET` para esse campo nessa tela (confirmado na leitura
  completa da tela, seção acima).

**Conclusão**: se, em produção, `SPARAMTO->PCONG` de alguma filial estiver atualmente `> 0`
(travado), **não existe, no código-fonte pesquisado, nenhuma rotina ativa capaz de
destravá-lo** pela interface do sistema — a única forma seria edição direta na base Oracle.
Isso é relevante tanto para decidir se a funcionalidade de "congelamento de impressão de NF"
deve ser recriada no sistema novo (parece ter sido abandonada deliberadamente, possivelmente
substituída por outro mecanismo de impressão fiscal fora do escopo pesquisado — impressoras
fiscais /SAT/NFC-e tornam esse fluxo de "spool represado" menos aplicável hoje) quanto para
alertar o time de operação sobre filiais eventualmente travadas hoje. **[Requer validação
humana]** com prioridade alta.

Fonte: `congela.prg`, `reimp_nf.prg` (lido por completo), `atrasocd.prg:60-145`,
`gan_1.prg:12775-12777`.

## `monitor_id.prg` — não é tela de manutenção, é monitoramento/alerta por e-mail

Para registro, já que o arquivo foi lido por completo: `monitor_id.prg` (`Function main()`,
1010 linhas) **não edita `SPARAMTO`** — é um job batch que, para cada filial em `SPARAMTO`, usa
`ConsultaId()` (somente leitura) para obter o valor atual de cada contador (nota fiscal,
NF serviço, cupom ×9, depósito, documento interno, romaneio, pré-romaneio, DAV, pré-venda,
ficha de trocas, NetMail, EAN — e também contadores de outras tabelas via `LASTID`/`FCADTAB`),
calcula o percentual de utilização de cada contador frente ao seu tamanho máximo de dígitos, e
projeta quantos meses/dias faltam para esgotar cada um (com base no volume de uso dos últimos
30/60/90 dias, tabelas de origem como `FRSAID`, `FNFSERV`, `FROMNOM`, `FTROCAS`, `MMENSAG`). O
resultado é exportado para CSV/ZIP e enviado por e-mail aos destinatários cadastrados em
`GANREGUA` sob a chave `_MONITORID`. Não gera nem consome números — é puramente um alerta
preventivo de esgotamento de contador. Confirma, por construção, que a lista de contadores
"vivos" hoje (os que valem a pena monitorar) é exatamente o subconjunto identificado na tabela
de migração acima.

Fonte: `monitor_id.prg:1-1010` (lido por completo).

## `m1_conciliacao.prg` — únicos pontos que tocam `SPARAMTO`

Arquivo é a integração ESB de Nota Fiscal de Serviço/Nota de Débito (M1 — Conciliação). Os
únicos trechos que tocam `SPARAMTO`:

- `m1_conciliacao.prg:85-95` — incremento de `PNUM_ND` (Nota de Débito) via
  `sparamto->pnum_nd := sparamto->pnum_nd+1` com `rec_lock`/`DbUnLock`. **Este trecho inteiro
  está dentro de um bloco de comentário `/* ... */`** (linhas 71-95, exemplo de dados de teste
  hardcoded como `aDadosDebito[1] := "043708379000100"` etc.) — ou seja, é código de exemplo
  morto, não executa. O incremento real de número de nota de débito, se existir, acontece por
  outro caminho não coberto por este trecho (possivelmente via `PegaId("NOTADEBITO",...)`, que
  já está listado na tabela de migração como 100% Oracle).
- `m1_conciliacao.prg:333-334` — `sele sparamto` / `sparamto->( dbseek(str(nfir,1)+ffir))`:
  apenas reposiciona o registro da filial para leitura subsequente de `PSERIENFES` (série de
  NFe de serviço).
- `m1_conciliacao.prg:396` — `fnfserv->fserie_nfe := sparamto->pserienfes`: leitura simples,
  copia a série de NFSe configurada na filial para o cabeçalho da nota de serviço sendo gerada.

Nenhuma escrita ativa em `SPARAMTO` neste arquivo.

Fonte: `m1_conciliacao.prg:71-95,300-409` (regiões lidas para esta análise).

## Outro ponto de escrita comentado (código morto): habilitação de NFC-e em contingência

`ganlib3.prg`, função `RetornoNFe_NFCE_Habilitada(hRetorno, nEmp, cFilial, cArqXML_Nome)`
(`ganlib3.prg:25962+`), processa o retorno do MFE (equipamento de contingência de NFC-e) e
deveria gravar em `SPARAMTO->PDTNFCE_CE`/`PHRNFCE_CE` (data/hora em que a NFC-e foi habilitada
em contingência na filial — campos já documentados no modelo de dados). **Todo o bloco que
gravaria esses dois campos está comentado** (`ganlib3.prg:25974-25986` para "habilitada" e
`25992-26002` para "desabilitada"), incluindo a chamada a uma função `MyReplace()` (utilitário
de replace com log, não coberto neste levantamento) que seria usada em vez de `REPLACE`/`:=`
direto. O que **permanece ativo** na mesma função é a atualização equivalente em outra tabela,
`ECADSAT` (colunas `NFCE_ATIVO`, `NFCE_DATA_ATIVACAO`, `NFCE_HORA_ATIVACAO`, por
`FILIAL`+`IP_MFE`) via SQL direto (`ganlib3.prg:26006-26029`). **[INFERÊNCIA]**: a informação de
habilitação de contingência de NFC-e parece ter **migrado de `SPARAMTO` (granularidade
filial) para `ECADSAT` (granularidade filial+equipamento MFE)** — mais granular, faz sentido já
que uma filial pode ter múltiplos equipamentos MFE. Os campos `PDTNFCE_CE`/`PHRNFCE_CE` do
modelo de dados devem ser tratados como **obsoletos/não mais alimentados** por este fluxo.
**[Requer validação humana]**: confirmar se algum outro fluxo ainda grava esses dois campos
antes de descartá-los na reimplementação.

Fonte: `ganlib3.prg:25961-26029`.

## Mensagens de erro/alerta literais (citadas para preservar o vocabulário do usuário final)

- `"Anos Anteriores, nao pode emitir N.Fiscal..."` — `congela.prg:28`
- `"Rotina Desativada"` — `congela.prg:95`
- `"ROTINA PARA TRAVAMENTO DE EMISSAO DE NOTAS FILIAL: "` — `congela.prg:123`
- `"Deseja realmente travar o spool de impressao ?"` — `congela.prg:127`
- `"travamento de impressoes realizado com sucesso !!"` — `congela.prg:145`
- `"Deseja realmente destravar o spool de impressao ?"` — `congela.prg:148`
- `"Destravamento de impressoes realizado com sucesso !!"` — `congela.prg:167`
- `"Rotina foi desabilitada !"` — `reimp_nf.prg:27`
- `"Nao foi encontrado o registro dos parametros da filial <X>. Avise o CPD..."` — padrão repetido
  dezenas de vezes em `ganlib2.prg` (ex.: 11018, 11052, 11081, 11110, 11143, 11178, 11207, 11236,
  11343, 11407, 11438, 11467, 11492, 11562, 11647, 11716, 11778, 11875) — mostrada sempre que o
  `DbSeek` do registro da filial em `SPARAMTO` falha antes de gerar um número.
- `"Avise o Suporte Tecnico de TI sequencia de documento interno estourada, doc.NAO
  PROCESSADO!!!"` — `ganlib2.prg:11304,11319,11363,11378`
- `"Avise o Suporte Tecnico de TI sequencia de romaneio estourada, doc.NAO PROCESSADO!!!"` —
  `ganlib2.prg:11421`
- `"Avise o Suporte Tecnico de TI sequencia de pre-romaneio estourada, doc.NAO PROCESSADO!!!"` —
  `ganlib2.prg:11450`
- `"Nao encontrei a tabela desejada "+pTabela` — `ganlib2.prg:11684,11802`
- `"A tabela nao foi informada"` — `ganlib2.prg:11689`
- `"L I B E R E o mais rapido possivel, o travamento inibe todo o GAN..."` — `gan_1.prg:12735`
- `"Opcao nao autorizado na sua senha..."` — `gan_1.prg:12247`
- `"Seu Perfil de acesso, nao permite cadastro de Cidade e Estado."` — `gan_1.prg:12163`
- `"lamento somente o MASTER pode acessa-la..."` — `gan_1.prg:12722`
- `"Nao existe a tabela "+cTabela+" no cadastro de IDs"` — `ganlib2.prg:11898` (alerta se
  `PegaId` terminar sem produzir nem número nem string)
- `"sequence nao encontrada (...)"` — logado (não é alerta de tela) em `erro_sustainurgente` via
  `LogTXT`, `ganlib5.prg:19860-19865`, sempre que `ExisteSequence()` não encontra a sequence
  Oracle esperada.

## Resumo dos pontos que exigem validação humana antes de reimplementar em Java

1. **Estado real de `regua("_SEQUENCES_INATIVAS")` em produção** — determina se o Java precisa
   suportar o caminho legado (campo `SPARAMTO` + lock) para algum tipo de documento, ou se pode
   assumir 100% sequence/gerador centralizado.
2. **`FREMCONT`** — origem/processo de carga do pool de números reservados para filiais
   `63`/`cCdSpCaj3()`; decidir equivalente em Java (ex.: pool de IDs pré-alocado vs. aumentar
   capacidade do contador).
3. **`PLETRACC`/"K,L,M,N"` (modelo de dados) vs. `PLETRAP`/`PLETRAS` (código ativo)** — parecem
   ser mecanismos diferentes/versões diferentes; esclarecer qual é o vigente.
4. **`PCONG`** — confirmar se alguma filial está hoje travada (`PCONG>0`) sem forma de
   destravar pela interface, e se a funcionalidade de "congelamento de spool de impressão" deve
   ser recriada no sistema novo ou formalmente descontinuada.
5. **`PDTNFCE_CE`/`PHRNFCE_CE`** — confirmar que foram substituídos por `ECADSAT` e podem ser
   tratados como obsoletos.
6. **Gap de overflow em `NFS2`** — decidir se o Java deve corrigir a ausência de checagem de
   limite/rotação de série que existe no legado para esse tipo específico.
7. **Campos novos identificados na tela `EST6_4`** não documentados no levantamento de dados
   anterior: `PORDER`, `PM_PLAN`, `PA_PLAN`, `PQMIN`, `PUSERD1`..`PUSERD4`, `PNF_A`, `PNF_C`,
   `PNF_D` — confirmar propósito de negócio de cada um (em especial `PNF_A/C/D`, que sugerem
   contadores paralelos de NF não usados em `PegaId`/`ConsultaId`) antes de decidir se entram no
   modelo Java.
8. **Timeout/lock órfão no loop `do while .t. ... if RLock() ... endif ... EndDo`** — confirmar
   se em produção já houve caso de travamento indefinido por processo morto sem `DbUnlock()`, e
   dimensionar timeout equivalente em Java (o legado não tem nenhum).
