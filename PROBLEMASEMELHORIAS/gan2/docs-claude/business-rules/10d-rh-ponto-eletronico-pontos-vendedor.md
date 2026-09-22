# Fase 2 — Regras de Negócio: Controle de Ponto Eletrônico (TAC) e Pontos/Bônus de Vendedor

> Dois sub-temas de RH de porte pequeno/médio, documentados juntos. Modelo de dados já mapeado em
> [data-model/11-integracoes-externas-rh-diversos.md](../data-model/11-integracoes-externas-rh-diversos.md),
> seções **RHLIBTAC** (linhas 872-901), **RHVEND** (linhas 905-943), **RHVENDED** (linhas 947-974) e
> **RHPONTO** (linhas 978-1005). Este documento reconstrói o **comportamento** lendo o corpo das
> funções: `rhintegrator.prg` (lido por inteiro, 384 linhas), `simulador_tac.prg` (lido por inteiro,
> 439 linhas), `monitor_tac.prg` (2080 linhas — lidas as seções `monitor_tac()`, `TAC_StatusMatricula`,
> `TAC_Config`, `TAC_Config_Geral`, `TAC_DashBoard`; demais telas de log/dashboard são reaproveitamento
> das mesmas funções de `ganlib3.prg` e não foram lidas linha a linha), `campanha_apur.prg` (lido por
> inteiro, 664 linhas), `mpoint.prg` (lido por inteiro, 957 linhas), `ganlib3.prg` (arquivo de 74 mil
> linhas — grep por `rhponto->`/`rhlibtac->`/`TAC_` e leitura em profundidade das funções
> `TAC_Funcionario_Sujeito`, `TAC_getParam`, `TAC_Sistema_Liberado`, `TAC_PontoOK`,
> `TAC_ImportarPonto`, `TAC_LiberarHE`, `TAC_CalculaJornadaDia`, `TAC_Habilitada`, `TAC_GeraLog`,
> `TAC_Liberacao_Gerente`, linhas 53700-54830), `caixa_lib.prg`/`caixa_lib_old.prg` (grep por
> `rhvend->`, leitura da função `AtuMatchPoint` e do trecho de PDV que a chama), `gan_23f.prg` (grep
> por `rhvend->`, leitura do trecho de débito/consistência de saldo, linhas ~27160-27190),
> `gan_467.prg` (grep por `rhvend->`, 1 ocorrência relevante confirmada), `bl_rotinas.prg` (grep por
> `rhvended`, leitura do trecho de vigência, linhas ~1170-1330), `cad_func_rm.prg` (grep por
> `rhvend`/`RHVENDED`, leitura da função `Func_demitido_rm`, linhas ~1099-1186).
>
> **Achado fora do escopo original que se mostrou essencial**: `gan_abce.prg` (não estava na lista de
> rotinas da Fase 1) é a **única rotina ativa** que grava pontos de campanha (Sony/Clube/baixa manual)
> diretamente em `RHVEND`. Foi inspecionado por grep dirigido (`hpganho`, `hpsony`, `hpclubelg`,
> `hpbxmanual`, `hpus_vr`) e leitura do trecho de tela de lançamento manual (linhas 26060-26150). Sem
> essa rotina, a conclusão sobre "como o vendedor ganha pontos" ficaria incompleta — ver seção 2.4.
>
> **Correção importante em relação à Fase 1**: a sigla **"HEX"** em `RHLIBTAC->TIPO` está confirmada
> no código — não é uma variação de "TAC", é o tipo usado exclusivamente para **liberação de Hora
> EXtra** (`TAC_LiberarHE`, `ganlib3.prg:54604`, grava `tipo with "HEX"`; tela associada tem o título
> "TAC-Liberacao de Hora Extra", `ganlib3.prg:54592`). É um mecanismo de negócio totalmente diferente
> do tipo `"TAC"` (que dispensa o funcionário da exigência de bater ponto) — ver seção 1.4.

---

## 1. Controle de Ponto Eletrônico (RHPONTO / RHLIBTAC)

### 1.1 O nome "TAC" não é explicado em nenhum comentário do código

Buscas dirigidas por "Terminal de Acesso/Controle", "TAC = ..." ou qualquer expansão da sigla não
encontraram nenhuma ocorrência no código-fonte. A única pista textual é a mensagem de tela
`"Controle Integrado de Ponto nao esta' habilitado!"` (`monitor_tac.prg:39`), que descreve a
*função* do módulo, não a sigla. **[INFERÊNCIA mantida da Fase 1]**: "TAC" designa o
terminal/sistema de marcação de ponto cujos arquivos chegam via `/home4/samba/tac/{prod|dev}/`.

### 1.2 Importação batch de marcações — `rhintegrator.prg`

Processo batch (roda como job, sem interação — `IsRunning("rhintegrator.xhb")` impede execução
concorrente, `rhintegrator.prg:44`) que:

1. Aborta sem processar nada se existir o arquivo `gan.bloq` (trava global do sistema) —
   `rhintegrator.prg:18-21`.
2. Aborta sem processar nada se a TAC não estiver habilitada globalmente (`TAC_Habilitada()`,
   regua `_rh_tac` contendo `"S"`) — `rhintegrator.prg:32-35`.
3. Limpa a área de interface (apaga `*.ok` antigos de `in/` e `out/`) — `rhintegrator.prg:49-54`.
4. Executa, nesta ordem, `TAC_LimparMarcacoes()`, `TAC_ImportarCargos()`,
   `TAC_ImportarAfastamentos()`, `TAC_ImportarPonto()` — `rhintegrator.prg:62-65`.

**Expurgo de 30 dias — confirmado.** `TAC_LimparMarcacoes()` roda **antes** de qualquer importação
nova e apaga fisicamente (`DbDelete`/`DELETE FROM`) todo registro de `RHPONTO` com
`data <= date()-30`:

```
IF !l_RHPONTO
   ...
   if rhponto->data <= date()-30
      ... DbDelete() ...
```
(`rhintegrator.prg:367`, caminho DBF; caminho Oracle equivalente em `rhintegrator.prg:379-381`:
`"DELETE FROM RHPONTO WHERE DATA <= ?"` com `date()-30`). Não há arquivamento prévio — é
**exclusão física e definitiva**, sem cópia para histórico.

**Importação de cargos** (`tac_cadcargo*.txt`) faz upsert em `RHCADCARGO` por `CODCARGO`
(`rhintegrator.prg:98-142`); novo registro é criado com `TAC = .f.` por padrão
(`rhintegrator.prg:126`) — ou seja, um cargo novo vindo do RM **começa fora** do controle de ponto
até ser explicitamente marcado `TAC = .t.` (tela não lida neste levantamento, fora do escopo:
`TAC_CadCargoRH`/`TAC_ParamCargo`, referenciadas em `monitor_tac.prg:87-88` mas definidas em outro
`.prg`).

**Importação de afastamentos** (`tac_afastamentos*.txt`) reconstrói `RHAFASTAM` por diferença: lê o
arquivo completo, filtra motivos configurados na régua `_RH_NAO_AFASTAMENTO` (descartados,
`rhintegrator.prg:210`), depois **apaga** todo registro de `RHAFASTAM` que não aparece no novo
arquivo (`rhintegrator.prg:220-265`) e insere os que faltam (`rhintegrator.prg:269-337`) — um
"full sync" por arquivo, não um append incremental.

### 1.3 Importação de marcações de ponto e regra de "DESCARTADA" — `TAC_ImportarPonto` (`ganlib3.prg:54300-54520`)

Layout do arquivo `pt*.txt` (`ganlib3.prg:54336-54346`): `OPERACAO ("I"nsert/"U"pdate/"D"elete) ;
CRACHA ; DATA(AAAAMMDD) ; HORA(minutos) ; HORA(texto) ; TIPO`. Linhas com menos de 6 campos
interrompem o processamento do arquivo **sem renomear** (`lRename` permanece `.F.`,
`ganlib3.prg:54388-54393`) — o arquivo fica pendente para nova tentativa no próximo ciclo.

Para operação `"I"`/`"U"`:
- Se já existe um registro com a chave exata (`CRACHA+DATA+HORA+TIPO`), a linha é **ignorada**
  (nenhuma gravação) — `ganlib3.prg:54405-54419`.
- Caso contrário, verifica se existe **outra** marcação do mesmo crachá/dia cuja `HORA` esteja a
  menos de `nDescarte` segundos de distância (parâmetro `int_min_pt` de `RHCFGTAC`, default 900s =
  15 min quando não informado, `ganlib3.prg:54329`). Se sim, a nova marcação é gravada com
  `DESCARTADA = .t.` (`ganlib3.prg:54427-54446`); caso contrário `DESCARTADA = .f.`. **A marcação
  descartada é sempre inserida na tabela** (nunca rejeitada) — ela só é excluída dos cálculos de
  jornada/consistência (`TAC_PontoOK`, `TAC_CalculaJornadaDia` filtram explicitamente
  `!rhponto->descartada`, `ganlib3.prg:54155,54683-54685,54697`).
- Operação `"D"` apaga fisicamente o registro de chave exata, se existir
  (`ganlib3.prg:54475-54503`).

Ao final, o arquivo é renomeado de `.txt` para `.ok` (`ganlib3.prg:54513-54516`) — não há
tratamento de erro parcial: se o processamento do arquivo falhar no meio (exceção não capturada),
o arquivo permanece com extensão `.txt` e será reprocessado do início no próximo ciclo, podendo
gerar registros duplicados nas linhas já processadas com sucesso (a checagem de "já existe com
chave exata" da seção acima é o único mecanismo de proteção contra isso).

### 1.4 `RHLIBTAC` — dois tipos com propósitos completamente diferentes

`RHLIBTAC->TIPO` só assume dois valores no código, e cada um tem semântica própria:

| Tipo | Propósito | Quem grava | Onde é lido |
|---|---|---|---|
| `"TAC"` | Dispensa (total) da exigência de bater ponto, por **filial** (cracha vazio) ou por **funcionário+período** | Tela `TAC_Config('FILIAL'\|'FUNC')`, `monitor_tac.prg:896-1179` | `TAC_Funcionario_Sujeito`, `ganlib3.prg:53707-53823` |
| `"HEX"` | Libera um **intervalo de horário específico** (Hora Extra) para um funcionário continuar operando o sistema além da jornada diária configurada | `TAC_LiberarHE`, `ganlib3.prg:54523-54631` (self-service, ou por gerente autorizado) | `TAC_PontoOK`, dentro do bloco de excesso de jornada, `ganlib3.prg:54226-54285` |

Ordem de índice: Order(1) = `TIPO+FILIAL+DTOS(DTINICIO)`, Order(2) =
`TIPO+STRZERO(CRACHA,6)+DTOS(DTINICIO)` (`ganlib3.prg:53767,53782,54116`; caminho Oracle equivalente
via `SELECT ... WHERE tipo=? AND filial=?/cracha=?`).

**Validação de conflito de período** (só no tipo `"TAC"`, tela `TAC_Config`): ao criar/alterar uma
liberação, o sistema varre os registros existentes da mesma chave (filial ou crachá) e rejeita com
*"Periodo informado conflita com um pre-existente!"* se o novo período se sobrepõe a um já
cadastrado (`monitor_tac.prg:1048-1054`). Não há essa mesma validação de sobreposição para `"HEX"`.

### 1.5 `TAC_Funcionario_Sujeito` — regra de precedência filial → funcionário → cargo (`ganlib3.prg:53707-53823`)

Para decidir se um funcionário está sujeito ao controle de ponto em uma data:

1. Identifica o crachá (por parâmetro direto, por login em `GANSENHA`, ou por código GAN via
   `VendedorPosiciona`). Se não localizar, retorna **não sujeito** (`.f.`) —
   `ganlib3.prg:53731-53758`.
2. Verifica exceções `RHLIBTAC` **por filial** (`TIPO="TAC"`, `CRACHA` vazio): se existir uma faixa
   de datas vigente para a filial do funcionário, `lRetorno` recebe o valor do campo `TAC` daquele
   registro (pode ser liberar `.t.` ou até reforçar `.f.`) — `ganlib3.prg:53764-53777`.
3. Verifica exceções `RHLIBTAC` **por funcionário** (`TIPO="TAC"`, `CRACHA` do funcionário): se
   existir faixa vigente, **sobrescreve** o resultado da filial (o `do while` percorre todos os
   registros e o último vigente prevalece — não há corte no primeiro match) —
   `ganlib3.prg:53782-53792` (caminho DBF) / `53803-53810` (caminho Oracle, que ordena por
   `dtinicio DESC` e usa o primeiro).
4. **Somente se o passo 2/3 deixou o funcionário "sujeito" (`lRetorno = .t.`)**, o código verifica o
   cargo em `RHCADCARGO->TAC`: se o cargo não estiver marcado como sujeito a TAC, o funcionário é
   liberado independentemente da filial/exceção (`ganlib3.prg:53813-53819`). Ou seja, **o cargo tem
   a palavra final** — mesmo uma filial 100% sujeita ao TAC não obriga um cargo não-operacional a
   bater ponto.

Note que, se nenhuma exceção de filial/funcionário existir, `lRetorno` permanece `.f.` (não sujeito)
— isto é, **por padrão, sem nenhuma configuração em `RHLIBTAC`, ninguém está sujeito ao TAC**; a
tabela funciona como *opt-in* (via filial) e não como *opt-out* de uma regra "todos sujeitos por
padrão". Isso é o oposto do nome sugerido pela Fase 1 ("liberação/exceção") — na prática
`RHLIBTAC` tipo `"TAC"` é o **único mecanismo que efetivamente coloca alguém sob controle de
ponto**, não apenas o que libera.

### 1.6 `TAC_Sistema_Liberado` — gate de acesso ao sistema (`ganlib3.prg:53872-54016`)

Função central chamada a cada login/transação GAN relevante (uso fora do escopo lido aqui). Fluxo:

1. Identifica o crachá (por parâmetro, login, ou código GAN — com atalho via régua
   `_RH_IGNORA_DEMITIDO` que tenta primeiro uma consulta SQL direta pelo `scodigo`,
   `ganlib3.prg:53909-53924`). Se não localizar, bloqueia com *"TAC-00: Usuario nao localizado"*.
2. Se o funcionário **não** está sujeito ao TAC (`TAC_Funcionario_Sujeito` = `.f.`), libera
   incondicionalmente (`ganlib3.prg:54005-54007`).
3. Se está sujeito, verifica **afastamento** (`RHAFASTAM`, por período): se afastado na data TAC
   corrente, bloqueia com mensagem *"Sistema nao disponivel! ... Funcionario: ... Periodo: ...
   Motivo: ..."* (`ganlib3.prg:53952-53991`) — **afastamento tem prioridade sobre a checagem de
   ponto**, ou seja, mesmo sem bater ponto, um funcionário afastado nunca chega a essa checagem.
4. Se não está afastado, chama `TAC_PontoOK` (seção 1.7).

### 1.7 `TAC_PontoOK` — consistência de marcações e limite de jornada (`ganlib3.prg:54086-54294`)

1. Busca parâmetros TAC do funcionário via `RHCFGTAC` (por `RHCADCARGO->CODCFGTAC`). **Se o cargo
   não tem TAC=.t. ou não há `RHCFGTAC` associado, `TAC_getParam` retorna `.f.` e `TAC_PontoOK`
   simplesmente não entra no bloco de validação** (`aParamTAC` vazio) — o `if` externo em
   `ganlib3.prg:54122` não executa, e a função retorna `lRetorno := .t.` (default) sem checar nada.
   Isso é coerente com a filial/funcionário já ter sido filtrado em `TAC_Funcionario_Sujeito`, mas
   significa que um cargo mal configurado (TAC=.t. sem `RHCFGTAC` válido) **libera silenciosamente**
   em vez de bloquear.
2. Chama `TAC_ImportarPonto` on-demand (import "sob demanda" das marcações daquele crachá, além do
   job batch do `rhintegrator.prg`) — `ganlib3.prg:54138`.
3. Busca as marcações do dia (não descartadas) ordenadas por hora. **Número ímpar de marcações**
   (falta a saída/retorno correspondente) → bloqueia com *"Marcacao de entrada/retorno nao
   localizada"* (`ganlib3.prg:54166-54168`; nota: o código testa `mod(len, 2)=0` mas o comentário e
   a mensagem indicam que a intenção é bloquear quando é **ímpar** — a expressão calcula par/ímpar
   de forma correta lendo o contexto, mas é uma condição pouco legível: `if mod(len(aMarcacao),2)=0`
   bloqueia quando a contagem é **par**, o que aparentemente está **invertido** em relação à intenção
   documentada no comentário/mensagem — ver seção "Pontos que exigem validação humana", item 3).
4. Se houver exatamente 3 marcações e o parâmetro `ALMOCO` (registrar ponto no almoço) estiver
   ativo, valida o intervalo mínimo de almoço (`MIN_ALMOCO`); se insuficiente, bloqueia com mensagem
   citando o intervalo mínimo exigido (`ganlib3.prg:54169-54185`).
5. Calcula a jornada trabalhada do dia (`TAC_CalculaJornadaDia`) somando os intervalos entre pares
   de marcações consecutivas (entrada/saída), e para a última marcação sem par, soma o tempo até o
   horário atual (`ganlib3.prg:54704-54714`) — ou seja, **mesmo sem ter batido a saída, o sistema
   conta o tempo corrido como jornada trabalhada** para fins de bloqueio de hora extra.
6. Se a jornada excede `MAX_HR_DIA`:
   - Se o excesso também ultrapassa `MAX_HE_DIA` (limite diário de hora extra), bloqueia
     definitivamente com mensagem citando os dois limites (`ganlib3.prg:54218-54221`) — **sem opção
     de autolibração**.
   - Senão, se está dentro da janela dos primeiros `INT_LIB_HE` segundos de excesso (default 30 min)
     e não há liberação `"HEX"` prévia, **o próprio usuário pode se autoliberar**: pergunta
     *"Jornada de trabalho de Xh excede o limite diario de Yh ^Deseja liberar Zh adicional(is)?"* e,
     se confirmado, chama `TAC_LiberarHE` para si mesmo (sem exigir autenticação de gerente nesse
     caminho específico, pois `cLoginLIB` já vem preenchido) — `ganlib3.prg:54245-54255`. **Este é
     um ponto de "aprovação automática sem gate humano independente"**: o próprio funcionário
     aprova sua própria hora extra dentro da janela de tolerância.
   - Fora dessa janela, exige liberação `"HEX"` prévia por horário (verificada contra
     `rhlibtac->hrinicio/hrfim`); se não houver liberação cobrindo o horário atual, bloqueia com
     mensagem pedindo para *"solicite ao gerente a liberacao"* (`ganlib3.prg:54276-54280`).

### 1.8 `TAC_LiberarHE` — liberação de hora extra por gerente (`ganlib3.prg:54523-54631`)

Quando chamada **sem** login pré-preenchido (fluxo "solicitar ao gerente"), exige autenticação
(`SessionSecurity`) e valida se quem autenticou é responsável pela filial: desenvolvedor
(`_desenv`), gerente regional (`montagrp("GTE.REGION")`), configurador TAC (`_rh_cfg_tac`), usuário
nível `"0"` (master), **ou** cadastrado em `SGANGER` para aquela filial (`ganlib3.prg:54569-54579`).
Se nenhuma dessas condições for atendida: *"Usuario nao autorizado para liberacao na filial X !"*.
Confirmada a liberação, grava `RHLIBTAC` com `TIPO="HEX"`, janela `[hora atual, hora atual +
intervalo]` e chama `TAC_GeraLog` (log em `RHLOGTAC`, com envio de e-mail **desabilitado** por
código morto `if .f. //lEnvEmail` — `ganlib3.prg:54760`).

### 1.9 Chave-mestra de habilitação e telas administrativas

- `TAC_Habilitada()` — gate global: só retorna `.t.` se a régua `_rh_tac` contém `"S"`
  (`ganlib3.prg:54719-54734`). Toda a engine de ponto (importação, validação, liberação) é
  desligável de uma vez por essa régua.
- `TAC_Config_Geral()` (`monitor_tac.prg:1184-1239`) é a tela que altera essa régua
  (`GANREGUA->RVALOR` da chave `_RH_TAC`), exigindo apenas uma justificativa textual livre e uma
  confirmação — sem aprovação de segundo usuário.
- `monitor_tac()` e `simulador_tac()` duplicam boa parte da lógica de consulta (status por
  matrícula, ver marcações, ver liberações de HE, ver afastamentos) — são essencialmente a mesma
  tela de consulta, uma exposta ao usuário final (`simulador_tac.prg`, sem controle de acesso por
  perfil) e outra ao time de configuração/gestão (`monitor_tac.prg`, com controle de acesso por
  grupo/régua e opções administrativas adicionais).
- Ajuste manual de marcação de ponto: dentro de `TAC_VerPonto` (tanto em `ganlib3.prg` — não lida
  em detalhe, referenciada por `monitor_tac.prg` — quanto na cópia em `simulador_tac.prg:168-307`),
  é possível inserir/alterar/excluir marcações de ponto diretamente na tela, gravando
  `OBSERVACAO` com o sufixo `" MANUAL"` (`simulador_tac.prg:256`) — é o único rastro de que a
  marcação não veio do terminal físico.

---

## 2. Pontos/Bônus de Vendedor (RHVEND / RHVENDED)

### 2.1 O campo `HPGANHO` está efetivamente "morto" no fluxo ativo

Levantamento de **todo** ponto de gravação de `RHVEND->HPGANHO`, `HPUSADO`, `HPSONY`, `HPCLUBELG`,
`HPGNATAL`, `HPBXMANUAL`, `HPUS_VR`, `HPUS_NATAL`, `HPPONTOS` no código-fonte:

| Campo | Gravado por | Situação |
|---|---|---|
| `HPGANHO` | Só `mpoint.prg:469,494` (zeragem) e `mpoint.prg:643` (atribuição) | **Código morto** — ver seção 2.2 |
| `HPUSADO` | `caixa_lib.prg:19901` / `caixa_lib_old.prg:19866` (`AtuMatchPoint`), `gan_23f.prg:27178,27183` | **Ativo** (débito no PDV) |
| `HPSONY`, `HPCLUBELG` | `gan_abce.prg:26119,26122` (lançamento manual) | **Ativo**, mas 100% manual |
| `HPBXMANUAL` | `gan_abce.prg:26135` (baixa manual) | **Ativo**, mas 100% manual |
| `HPUS_VR` | `gan_abce.prg:25973,25990,33400,33429` | **Ativo** (rotina de relatório/vale-refeição, fora do escopo detalhado deste documento) |
| `HPUS_NATAL` | `gan_23f.prg:27184` (só como "sobra" do cálculo de HPUSADO, seção 2.5) | **Ativo**, indireto |
| `HPGNATAL`, `HPPONTOS` | Nenhum ponto de gravação ativo encontrado (só leitura/exibição) | **Sem gravador ativo localizado** |

Ou seja: o saldo de pontos "ganhos" que o PDV soma para calcular o teto de desconto
(`HPGANHO+HPCLUBELG+HPSONY+HPGNATAL+HPPONTOS`, seção 2.5) tem, na prática de código ativo, **apenas
dois componentes alimentados de fato** (`HPSONY` e `HPCLUBELG`, e mesmo esses só por lançamento
manual em `gan_abce.prg`) — `HPGANHO` (o campo de maior peso semântico, "pontos ganhos" genéricos) e
`HPGNATAL`/`HPPONTOS` não têm gravador ativo identificado neste levantamento.

### 2.2 `mpoint.prg` está desativado desde 2007 — o corpo inteiro da apuração é código morto

`mpoint.prg` é o programa histórico de apuração automática de "Match Point" a partir das vendas
(`VMBASE`). Seu `function main()` começa assim:

```
set proc to ganlib1
set proc to ganlib2 addi
ambiente()

* fim do match point 22/08/2007
GravaJob("mpoint")
close all
quit

set exclu off
set dele on
tb("erent")
...
```
(`mpoint.prg:27-39`)

O comentário *"fim do match point 22/08/2007"* seguido de `GravaJob("mpoint"); close all; quit` faz
o programa **encerrar imediatamente** ao ser executado — em Harbour/xHarbour, `quit` quando
executado dentro de `main()` termina o processo. **Todo o restante do arquivo (920 linhas, ~96% do
arquivo)** — toda a lógica de filtragem de vendas válidas, cálculo de cota, apuração de pontuação
de gerente (`RHGERCON`), zeragem e atualização de `RHVEND->HPGANHO`/`HPUSADO`, e resgate — é
**inalcançável**. O job ainda existe no menu/scheduler (grava `GravaJob("mpoint")` como se tivesse
rodado com sucesso) mas não executa nenhuma regra de negócio de fato desde a data indicada no
comentário. Isso está descrito explicitamente aqui porque a Fase 1 listava `mpoint.prg` como rotina
relevante para "pontuação de vendedor" sem indicar que está desativado.

### 2.3 `campanha_apur.prg` é o sucessor ativo — mas grava em `FVENDPTS`, não em `RHVEND`

`campanha_apur.prg` (cabeçalho datado de 02/2005, mas com manutenções até pelo menos 2021 pelas
tags `RFS36907`) é o job batch atualmente ativo (sem `quit` prematuro) que:

1. Determina a janela de datas a apurar a partir da vigência das campanhas ativas em `FCAMP`
   (`!cinativa`) — `campanha_apur.prg:63-80`.
2. Filtra vendas válidas de `VMBASE` (exclui quantidade negativa, notas com tipo de documento fora
   de `"VM_VF_MF_"`, notas de entrada `SNFENTR>0`, e vendas com devolução associada em `FRSDV`) —
   `campanha_apur.prg:118-187`.
3. Para cada campanha ativa (`FCAMP`) e cada venda elegível, resolve o produto real (tratamento de
   códigos "99" via `FRSCOMP`/`FRS_ANT`/`TLOJVFCP`/`MAT`), calcula a margem (`bporc_mg2`, com
   tratamento especial de conjuntos via `STRU`) e busca a regra de pontos em `FMP`
   (cópia local de `FCAMP_PRO`) por produto+tabela+período, aplicando o filtro de margem mínima
   (`mmarg`) — `campanha_apur.prg:233-336`. Grava o resultado em `VCBASE` (uma linha por
   venda/campanha elegível), com `BPONTOS = BQTE * MPTS` (venda) ou `BVRNF` (resgate, tipo `"2"`,
   caminho hoje **comentado e não usado** — `campanha_apur.prg:129-138` está todo comentado, então
   **na prática só o tipo `"1"` (venda) é gerado**).
4. **Zera** `FVENDPTS->CPGANHO`/`CPUSADO` de todos os vendedores de cada campanha antes de
   reapurar (`campanha_apur.prg:359-400`) — recálculo completo a cada execução, não incremental.
5. Soma `VCBASE->BPONTOS` por vendedor+campanha e grava em `FVENDPTS->CPGANHO`
   (`campanha_apur.prg:463-476` no caminho legado DBF; `campanha_apur.prg:405-477` no caminho
   Oracle/`vcbase` — ambos escrevem em **`FVENDPTS`**, tabela fora do escopo original deste
   documento).

**Todo o trecho que atualizaria `RHVEND`/`RHGERCON` diretamente está comentado**
(`campanha_apur.prg:580-648`, incluindo o bloco de apuração de pontuação de gerente e o de resgate)
— ou seja, mesmo o sucessor ativo de `mpoint.prg` não grava mais em `RHVEND`. A apuração de campanha
"Sony/Clube/Natal" citada no propósito de negócio de `RHVEND` (Fase 1) hoje só existe, de fato, como
saldo em `FVENDPTS` (consumido por relatórios em `gan_abce.prg`, ex.: linhas 35227-35256), **não**
como saldo em `RHVEND`. O saldo em `RHVEND` que o PDV consulta (seção 2.5) está desconectado dessa
apuração automática.

### 2.4 Como o vendedor "ganha" pontos em `RHVEND`, na prática atual — lançamento manual (`gan_abce.prg`)

Não localizada nas rotinas listadas na Fase 1, a tela "CADASTRO DE PONTOS CAMPANHA MATCH POINT"
(`gan_abce.prg:26074-26150`) é a única rotina ativa que grava `HPSONY`/`HPCLUBELG`/`HPBXMANUAL`
diretamente em `RHVEND`:

1. Operador digita o código do vendedor (`viewseek`/`test_seek` contra a cópia local `rhtmp` de
   `RHVEND`) — `gan_abce.prg:26096`.
2. Tela mostra o extrato atual (ganhos, usados, saldo) e pergunta *"Deseja inserir pontos para este
   vendedor [S/N]?"*. Se sim, pede a quantidade e pergunta *"Estes pontos iram para Clube (L)G ou
   (S)ONY ?"*, gravando em `HPCLUBELG` ou `HPSONY` conforme a resposta (`gan_abce.prg:26110-26126`).
3. Senão, pergunta *"Deseja dar baixa nos pontos deste Vendedor [S/N]?"*; se sim, pede a quantidade,
   confirma com *"Confirma baixa de pontos [S/N]?"* e soma o valor a `HPBXMANUAL`
   (`gan_abce.prg:26127-26138`).

**Não há nenhuma validação contra vendas reais, campanha vigente, ou limite de saldo** nesta tela —
é lançamento livre por digitação, sujeito apenas a uma confirmação `S/N` simples (sem
autenticação adicional, aprovação de segundo usuário, ou trilha de auditoria além do próprio
registro em `RHVEND`/`RHLOGTAC`-equivalente, que aqui **não é gravado** — `TAC_GeraLog` não é
chamado neste fluxo). Isso é um mecanismo de "aprovação automática sem gate humano" na prática: a
única barreira é a pergunta S/N ao próprio operador que está fazendo o lançamento.

### 2.5 Uso de pontos no PDV — tabela de preço `"66"` / condição de pagamento `"MP"`

Dois caminhos distintos e **não equivalentes** debitam `HPUSADO`:

**Caminho A — com checagem de saldo (`gan_23f.prg:27162-27187`)**, disparado ao imprimir a nota
fiscal de um pedido cuja tabela é `"66"`:
```
sele rhvend
seek "1"+scadger->rcod
if found() .and. ((rhvend->hpganho+rhvend->hpclubelg+rhvend->hpsony+rhvend->hpgnatal+rhvend->hppontos)-
                   (rhvend->hpusado+rhvend->hpus_natal+rhvend->hpus_vr+rhvend->hpbxmanual))
                   <(fcarped->cvrtot+fcarped->cvrfret)
   myalert("Preco do produto e' maior que^ saldo de pontos do vendedor !!!")
   exit
elseif !found()
   myalert("Vendedor nao encontrado no cadastro^ ^VERIFIQUE !!!^^")
   exit
elseif ... // saldo suficiente
   ...
```
(`gan_23f.prg:27162-27171`). Se o saldo é suficiente, debita `HPUSADO` diretamente pelo valor total
do pedido (`CVRTOT+CVRFRET`). Se o saldo *ficaria* negativo mas o teto amplo (incluindo `HPGNATAL`)
ainda cobre parcialmente, o excedente é jogado em `HPUS_NATAL` (`gan_23f.prg:27174-27186`) — uma
regra de "estouro controlado" em que o sistema **permite o desconto mesmo faltando saldo na cesta
principal**, desde que a cesta combinada com `HPGNATAL` cubra, redistribuindo o excesso para
`HPUS_NATAL`. **Como não há gravador ativo de `HPGNATAL`, esse "colchão" hoje está sempre zerado**,
tornando esse caminho de "sobra" praticamente inatingível em produção — mas o código não impede
saldo negativo em `HPUS_NATAL` se `HPGNATAL` também não cobrir (`sobra` pode ficar negativo e ainda
assim é somado a `HPUS_NATAL` sem novo bloqueio).

**Caminho B — sem checagem de saldo (`AtuMatchPoint`, `caixa_lib.prg:19880-19912` /
`caixa_lib_old.prg` idêntico)**, disparado no fechamento/reimpressão do pedido quando
`fcarped->ctab=="66" .and. fcarped->ccpgto=="MP"` (condição de pagamento "Match Point", chamadas em
`caixa_lib.prg:18514` e `caixa_lib.prg:19196`):
```
static procedure AtuMatchPoint
parameters cVend, nResgate
...
tb("rhvend")
seek "1" + cVend
if !eof()
   rec_lock(.t.)
   repl rhvend->hpusado with ( rhvend->hpusado + nResgate )
   unlock
endif
```
(`caixa_lib.prg:19881-19904`). **Esta rotina não valida saldo — apenas soma o valor ao usado,
incondicionalmente**, podendo deixar `HPUSADO` maior que o total ganho (saldo negativo) sem
qualquer alerta. Como o Caminho A e o Caminho B são acionados em pontos distintos do fluxo de
pedido/PDV (impressão de NF vs. fechamento/gravação do pedido de tabela `"66"`/condição `"MP"`),
existe a possibilidade real de o mesmo pedido passar pelos dois — o que reforça, e não substitui, o
risco de estouro de saldo. **[INFERÊNCIA]**: pela leitura isolada dos dois trechos não foi possível
confirmar se ambos os caminhos disparam sempre juntos para o mesmo pedido ou se são mutuamente
exclusivos conforme a tela/fluxo do operador (telas de PDV não lidas por inteiro neste
levantamento) — ponto para validação humana (seção 4).

**Resposta às perguntas-guia**: não há bloqueio duro de saldo insuficiente no Caminho B, e mesmo o
bloqueio do Caminho A tem uma via de "sobra" para `HPUS_NATAL` que, na prática, não impede saldo
negativo se `HPGNATAL` for zero — ou seja, o sistema **permite saldo negativo** de pontos de
vendedor em mais de uma situação, apesar de existir uma mensagem de bloqueio nominal ("Preco do
produto e' maior que saldo de pontos do vendedor").

### 2.6 `RHVENDED` — vigência de vínculo vendedor/linha/tabela

Estrutura confirmada (Fase 1): `VEMP+VVEND` como chave, com `VDTINI`/`VDTFIM` delimitando a vigência
(`VDTFIM` nulo = vigente). Consultas confirmadas em dois consumidores:

- **`bl_rotinas.prg:1185-1286`** (geração de boletim de indicadores do vendedor): percorre todos os
  registros de `RHVENDED` vigentes no mês de apuração (`vdtini <= fim_mes AND (vdtfim IS NULL OR
  vdtfim >= inicio_mes)`) e, quando existe mais de um registro de linha/tabela vigente no período,
  **usa apenas o último** (`cTabela`/`cLinha` são sobrescritos a cada iteração do laço interno sem
  break antecipado, `bl_rotinas.prg:1220-1233`) — comentário no próprio código confirma a intenção:
  *"Calcula apenas pela ultima tabela"*. Antes de gerar o boletim, verifica se o vendedor está ativo
  (`GANSENHA->SDESLIG = .f.`, cargo `"VENDEDOR"`, nome não é `"DEMITIDO"`) — vendedor
  desligado/demitido não gera boletim mesmo tendo `RHVENDED` vigente na data (`bl_rotinas.prg:1237-
  1240`).
- **`mpoint.prg:584-635`** (código morto, seção 2.2, mas ilustra a intenção original de negócio):
  usava `RHVENDED->VDTINI/VDTFIM` para decidir a **qual tabela de comissão de gerente (`RHGERCON`)**
  atribuir os pontos de uma venda, cruzando a vigência do vendedor na linha com a vigência do
  gerente naquela mesma tabela — evidência de que `RHVENDED` também alimentava (ou alimentaria) o
  cálculo de comissão de **gerente**, não só de vendedor, mas esse caminho específico está morto
  junto com o resto de `mpoint.prg`.
- **`cad_func_rm.prg:1099-1186`** (`Func_demitido_rm`, processamento de demissão vindo da interface
  RM): ao demitir um funcionário marcado como vendedor (`aFunc[FUN_LETRA]` em `"_V_"`), localiza o
  registro `RHVENDED` mais recente daquele vendedor e **fecha a vigência**
  (`RhVended->vdtfim := CtoD(afunc[FUN_DATA_DEM])`, `cad_func_rm.prg:1149`) — se o vendedor demitido
  não tiver nenhum registro em `RHVENDED`, a demissão é registrada como erro em arquivo de log
  (*"Funcionario sem registro em RHVENDED para demissao."*, `cad_func_rm.prg:1179`) mas **não
  interrompe** o processamento do restante da interface (grava o erro e segue). Não foi localizada,
  em nenhum arquivo lido ou grepado neste levantamento, a rotina que **cria** o primeiro registro de
  `RHVENDED` na contratação/promoção a vendedor — presume-se cadastro manual em tela não incluída no
  escopo desta Fase 2 (**[INFERÊNCIA]**, ponto para validação humana).

### 2.7 `RHVEND->HNIVEL` usado fora do PDV — comissão fiscal/contábil (`gan_467.prg`)

Única ocorrência relevante de `RHVEND->` em `gan_467.prg` (módulo fiscal/contábil, arquivo de 62 mil
linhas): `sele rhcomis; seek rhvend->hnivel` (`gan_467.prg:12352-12353`), posicionando a tabela de
comissão (`RHCOMIS`) pelo nível do vendedor associado à venda sendo processada. Confirma que
`HNIVEL` é usado como chave de faixa de comissão em pelo menos dois módulos (o de campanha/pontos e
o fiscal/contábil), reforçando que é um campo estrutural do cadastro do vendedor e não específico do
programa de pontos.

---

## 3. Mensagens de erro/alerta citadas literalmente (índice de conferência rápida)

| Mensagem | Contexto | Fonte |
|---|---|---|
| "Preco do produto e' maior que^ saldo de pontos do vendedor !!!" | Saldo insuficiente de pontos (Caminho A, tabela "66") | `gan_23f.prg:27166` |
| "Vendedor nao encontrado no cadastro^ ^VERIFIQUE !!!^^" | Vendedor não localizado em `RHVEND` ao aplicar desconto de pontos | `gan_23f.prg:27169` |
| "Deseja inserir pontos para este vendedor [S/N] ?" | Início do lançamento manual de pontos Sony/Clube | `gan_abce.prg:26110` |
| "Estes pontos iram para Clube (L)G ou (S)ONY ?" | Escolha do "bucket" de pontos no lançamento manual | `gan_abce.prg:26115` |
| "Deseja dar baixa nos pontos deste Vendedor [S/N] ?" | Início de baixa manual de pontos | `gan_abce.prg:26127` |
| "Confirma baixa de pontos [S/N] ?" | Confirmação final de baixa manual | `gan_abce.prg:26133` |
| "Sistema nao disponivel! ...Funcionario:...Periodo:...Motivo:..." | Bloqueio de acesso por afastamento (`RHAFASTAM`) vigente | `ganlib3.prg:53956-53961` |
| "Marcacao de entrada/retorno nao localizada" | Número de marcações de ponto do dia inconsistente (par/ímpar) | `ganlib3.prg:54167` |
| "Marcacao de entrada nao localizada" | Nenhuma marcação encontrada no dia, mas jornada exigida | `ganlib3.prg:54187` |
| "Intervalo de Xh de almoco ^inferior a Yh (minimo permitido)." | Intervalo de almoço registrado abaixo do mínimo configurado | `ganlib3.prg:54181` |
| "Jornada de trabalho de Xh excede o limite diario de Yh ^Deseja liberar Zh adicional(is) ?" | Autoliberação de hora extra dentro da janela de tolerância | `ganlib3.prg:54247-54249` |
| "Jornada de trabalho de Xh ...^Se necessario, solicite ao gerente a liberacao de Zh adicional(is)" | Bloqueio por hora extra fora da janela de autoliberação, sem liberação `HEX` vigente | `ganlib3.prg:54261-54263,54277-54279` |
| "Usuario nao autorizado para liberacao na filial X !" | Usuário sem perfil de gerente tentando liberar HE de terceiro | `ganlib3.prg:54581` |
| "TAC-00: Usuario nao localizado" | Crachá/login/código GAN não localizado em `GANSENHA` | `ganlib3.prg:53944,54845` |
| "Periodo informado conflita com um pre-existente!" | Sobreposição de datas ao cadastrar exceção `RHLIBTAC` tipo "TAC" | `monitor_tac.prg:1051` |
| "Controle Integrado de Ponto nao esta' habilitado!" | Régua `_rh_tac` desligada ao abrir `monitor_tac()` sem perfil de config | `monitor_tac.prg:39` |
| "Rotinas da TAC nao estao habilitadas ..." | Idem, em `simulador_tac()` | `simulador_tac.prg:22` |

---

## 4. Pontos que exigem validação humana antes de reescrever em Java

1. **`HPGANHO` (e `HPGNATAL`, `HPPONTOS`) não têm nenhum gravador ativo** (seção 2.1) — confirmar
   com o time de negócio se o programa de pontos "genéricos"/Natal ainda existe operacionalmente
   (talvez via processo externo ao GAN não coberto neste repositório) ou se esses campos são
   resíduo histórico que pode ser descontinuado na reescrita.
2. **`mpoint.prg` está morto desde 22/08/2007** (seção 2.2) mas ainda é referenciado como rotina
   "de pontuação de vendedor" em documentação/menus — confirmar que nenhum processo de negócio
   depende dele continuar "rodando" (mesmo que sem efeito) antes de removê-lo na migração.
3. **Possível inversão de lógica em `TAC_PontoOK`** (`ganlib3.prg:54166`,
   `if mod(len(aMarcacao),2)=0 ... "Marcacao de entrada/retorno nao localizada"`) — validar com
   quem opera o TAC hoje se um número **par** de marcações realmente deveria bloquear (nesse caso a
   mensagem estaria descrevendo mal a causa) ou se há uma inversão de sinal a corrigir. Não foi
   possível confirmar o comportamento esperado sem um caso de teste real/ambiente de homologação.
4. **Desconexão entre `campanha_apur.prg`/`FVENDPTS` e o saldo de `RHVEND` consultado pelo PDV**
   (seções 2.3 e 2.5) — o saldo que o operador vê e usa no fechamento de venda (`RHVEND`) não é
   alimentado pela apuração automática de campanha (que grava em `FVENDPTS`). Confirmar se isso é
   deliberado (campanha "Match Point"/tabela "66" é um programa **diferente** de Sony/Clube, cada
   um com sua tabela) ou se é uma lacuna de integração nunca fechada após a migração de `mpoint.prg`
   para `campanha_apur.prg`.
5. **Lançamento manual de pontos sem trilha de auditoria** (`gan_abce.prg:26074-26150`, seção 2.4)
   — não grava log equivalente ao `TAC_GeraLog`/`RHLOGTAC` usado no módulo de ponto. Definir se a
   reescrita em Java deve introduzir auditoria (usuário, data/hora, valor anterior/novo) nesse
   lançamento, hoje inexistente.
6. **Caminho B (`AtuMatchPoint`) não valida saldo** (seção 2.5) — decidir se, na reescrita, o débito
   de pontos no fechamento do PDV deve sempre passar por uma validação central de saldo (hoje
   duplicada e inconsistente entre `gan_23f.prg` e `caixa_lib.prg`), e esclarecer com o time de PDV
   se os dois caminhos (impressão de NF vs. fechamento de pedido) são de fato ambos alcançáveis para
   o mesmo pedido de tabela "66"/condição "MP", ou mutuamente exclusivos por fluxo de tela.
7. **Criação inicial de `RHVENDED`** (seção 2.6) não foi localizada em nenhuma rotina lida ou
   grepada — mapear a tela de cadastro/promoção de vendedor responsável por isso antes de
   reescrever o fluxo de vigência de linha/tabela.
8. **Cargo sem `RHCFGTAC` associado libera silenciosamente** (`TAC_PontoOK`, seção 1.7, item 1) —
   confirmar se esse comportamento (cargo marcado `TAC=.t.` mas sem parâmetros configurados = sem
   bloqueio nenhum) é aceitável ou se deveria ser tratado como erro de configuração bloqueante.
9. **Autoliberação de hora extra pelo próprio funcionário** (seção 1.7, item 6) dentro da janela de
   tolerância (`INT_LIB_HE`, default 30 min) — confirmar com RH se esse autoatendimento é
   intencional (reduzir atrito operacional) ou se deveria sempre exigir liberação de terceiro
   (gerente), já que o restante do fluxo (fora da janela) exige.
10. **Expurgo físico de `RHPONTO` após 30 dias, sem arquivamento** (seção 1.2) — confirmar
    requisito legal/trabalhista de retenção de marcações de ponto (no Brasil, historicamente exigido
    por prazos maiores que 30 dias em outros formatos/sistemas) antes de manter essa mesma política
    de expurgo agressivo no sistema novo; se houver exigência de retenção mais longa, isso é uma
    mudança de comportamento a decidir, não apenas uma migração 1:1.
11. **Sigla "TAC" nunca expandida no código-fonte** (seção 1.1) — confirmar com o time de RH/negócio
    o significado exato para documentação correta no sistema novo.
