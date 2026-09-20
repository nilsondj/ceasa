# Regras de Negócio — Login, Senha, Segurança e Perfil de Acesso (GAN)

> Escopo: autenticação, política de senha, bloqueio/desbloqueio de usuário, perfis/permissões de acesso e rotinas
> correlatas de segurança do sistema GAN (Fast Shop). Fontes principais: `apilg.prg`, `libsecurity.prg`,
> `api-authentication.prg`, `cad_email_gansenha.prg`, `atualiza_gansenha.prg`, `desbloq_senha_1/2/3.prg`,
> `ger_user_treina.prg`, `ss_gan_menu_perfil.prg`, `ss_gan_menu_plantao.prg`, `ss_gan_menu_pendcx.prg`,
> `ctrl_login.prg`, `ctrl_login1.prg`, `altpwdhp.prg`, e funções utilitárias em `ganlib1.prg` e `libintegra.prg`.
>
> A tabela central de usuários é `GANSENHA` (ver `docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md`).
> Tabelas de suporte à segurança identificadas nesta fase: `ULTSENHAS` (histórico de senhas), `TBCHNPASS` (fila de
> solicitações de reset), `GANSAFETY` (matriz de permissões por usuário/módulo/nível), `GANSAFEMOD` (bloqueio global
> de opções de menu), `SGANGER` (vínculo usuário × filial/tabela para escopo gerencial), `FTAB_ACESS` (tabelas de
> acesso liberadas a um login).

## Visão Geral da Arquitetura de Segurança

O controle de acesso do GAN é centralizado na classe `SessionSecurity` (`libsecurity.prg:10-73`), instanciada como
`SessionSecurity():New()`. Essa classe mantém em memória o usuário autenticado, sua senha (sempre already
"criptografada" — ver seção de criptografia), empresa/filial, nível, cargo, e os parâmetros de política de senha e
de conexão LDAP lidos das "réguas" de configuração (`REGUA()`), uma tabela de parâmetros chave/valor do GAN
(`libsecurity.prg:80-97`).

Os principais parâmetros de segurança configuráveis via régua (`GANREGUA`) identificados são:
- `_SEG_LEN_PASSWORD` — tamanho do campo de senha (default 13 se não configurado) (`libsecurity.prg:80-81`).
- `_SEG_NRO_TENTATIVAS` — número máximo de tentativas de login antes de recusar novas tentativas na mesma tela
  (default 3) (`libsecurity.prg:83-84`).
- `_AUTENTICACAO_LDAP` — liga/desliga autenticação via LDAP/Active Directory (valor `"S"` ativa)
  (`libsecurity.prg:86`).
- `_PASSEXPIRATIONDAYS` — quantidade de dias de validade da senha antes de forçar troca (`libsecurity.prg:286`).
- `_PASSMINLENGHT` — tamanho mínimo de senha exigido na troca de senha (`libsecurity.prg:885`).
- `_PASSMAXAGE` — **apesar do nome sugerir "idade máxima", este parâmetro é usado como a quantidade de senhas
  anteriores que não podem ser reutilizadas** (histórico de senhas) (`libsecurity.prg:886,1038`) — nome de
  parâmetro enganoso, atenção na reimplementação. **[INFERÊNCIA: nome do parâmetro não reflete seu uso real]**.
- `_ACESSO_GERENCIAL` — lista de logins autorizados a se autenticar em modo "Senha Gerencial" (nTipoAut=2) quando
  a autenticação é via LDAP (`libsecurity.prg:323`).
- `_CARGO_EMAIL`, `_GGERALOPER`, `_GREGIONAL` — usados no fluxo de autoatendimento de desbloqueio de senha para
  decidir hierarquia de aprovação (`desbloq_senha_1.prg:117,235,251,267`).

## Criptografia / Armazenamento de Senha (LE_CRIPTO) — Achado Crítico de Segurança

A senha nunca é armazenada como hash criptográfico forte. A função `LE_CRIPTO(Texto, lDescrip)`
(`ganlib1.prg:28121-28150`) implementa uma cifra de substituição **simétrica e reversível**, não um hash:

- Ao "encriptar" (`lDescrip` = falso/omitido): pega o valor em maiúsculas (`upper(alltrim(Texto))`), calcula
  `iChave` a partir da soma dos dígitos do código ASCII do **primeiro caractere** do texto original mais 9, e soma
  esse deslocamento (`iChave`) ao código ASCII de cada caractere da string (uma espécie de cifra de César com chave
  derivada do próprio primeiro caractere).
- Ao "decriptar" (`lDescrip` = verdadeiro): percorre `iasc` de 33 a 96 procurando qual caractere, quando cifrado,
  produz o mesmo primeiro caractere do texto informado, redescobre `iChave` e subtrai o deslocamento de cada
  caractere para recuperar o texto original.
- Isso significa que a "senha criptografada" gravada em `GANSENHA.SSENHA` é **reversível por qualquer pessoa que
  conheça o algoritmo** — não há salt, não há função de hash unidirecional (bcrypt/PBKDF2/Argon2 etc.).
  **Recomenda-se fortemente, na reimplementação em Java, substituir este mecanismo por um hash forte com salt
  (BCrypt/Argon2), nunca reproduzir o algoritmo reversível.** (`ganlib1.prg:28121-28150`)
- Comprovação: `LE_CRIPTO("FAST")` produz a string literal `"VQcd"` — e essa string aparece **hardcoded** em
  `libsecurity.prg:347` (`::Password == "VQcd"`) como gatilho de expiração forçada. Isso confirma que **toda conta
  nova criada pela integração de RH recebe a senha inicial literal `"FAST"`** (ver `apilg.prg:776`:
  `GanSenha->ssenha := le_cripto("FAST")`), e o sistema força a troca dessa senha no primeiro login comparando o
  valor cifrado contra a constante `"VQcd"` (`libsecurity.prg:347`).

## Fluxo de Login / Autenticação (Interativo — Terminal GAN)

O fluxo de captura de credenciais é feito pelo método `SessionSecurity:GetAuthentication(nTipoAut, lComMensagem,
aPosUser, aPosPassword, lEditaUser)` (`libsecurity.prg:175-267`):

1. Exibe uma tela (padrão ou em posição customizada) solicitando **Usuário** e **Senha** (senha mascarada,
   `PICTURE "@S13" PASSWORD`) (`libsecurity.prg:206-217`).
2. Se o usuário pressionar ESC, a autenticação é cancelada.
3. Caso contrário, o valor de senha digitado é imediatamente cifrado com `LE_CRIPTO` antes de qualquer comparação
   (`::Password := le_cripto(alltrim(cSenha))`) (`libsecurity.prg:223`).
4. Chama `::Authenticate(nTipoAut, lComMensagem)` para validar as credenciais (`libsecurity.prg:225`).
5. **Exceção de ambiente de não produção**: se a autenticação falhar e o sistema **não** estiver em produção
   (`!AreaSistema("Producao")`), o operador pode confirmar um diálogo "Ignora senha?" (`SN(...)`) para forçar o
   login mesmo com senha incorreta — mecanismo de conveniência para ambientes de teste/homologação
   (`libsecurity.prg:227-231`). **Risco de segurança se replicado indevidamente em produção — não portar esse
   bypass para o ambiente Java de produção.**
6. Se o código de restrição retornado for `"01"` (senha expirada), o sistema **força a troca de senha**
   imediatamente via `::ChangePassword(nTipoAut)`; se o usuário não completar a troca, o acesso é negado
   (`libsecurity.prg:233-250`).
7. Se a autenticação falhar por outro motivo, incrementa um contador de tentativas; ao atingir
   `_SEG_NRO_TENTATIVAS` tentativas, a tela é fechada com a mensagem `"Acesso negado!^Numero maximo de tentativas
   esgotado."` (`libsecurity.prg:252-259`). Note-se que esse contador é **apenas de sessão/tela** (não persiste
   nem bloqueia a conta permanentemente no banco — ver seção de Bloqueio abaixo para a diferença).

### Validação de Credenciais — `Authenticate(nTipoAut, lComMensagem)`

Método central de autenticação (`libsecurity.prg:276-403`). Parâmetro `nTipoAut`: **1** = senha padrão GAN
(campo `GANSENHA.SSENHA`), **2** = senha gerencial (campo `GANSENHA.SGER`).

1. Busca o registro do usuário em `GANSENHA` pelo login (`SELECT sSenha, sGer, sEmp, sFilial, sNivel, sCodigo,
   sNomeReal, sNetMail, sCargo, sEMail, sDTultalt FROM gansenha WHERE sNome = ? ORDER BY sdeslig, sr_recno DESC`)
   — o `ORDER BY sdeslig` prioriza registros não desligados quando há múltiplas linhas para o mesmo login
   (`libsecurity.prg:278-291`).
2. Se não encontrar nenhum registro: código de restrição `"03"` — "Usuario invalido ou inexistente" e mensagem
   **"Usuario nao encontrado!"** (`libsecurity.prg:294-298`).
3. **Se autenticação LDAP está ativa** (`::LDAP_Ativo`): delega a validação de senha ao Active Directory via
   `LDAP_VERIFYPASSWORD(usuario, senha, servidor, porta, ssl, sufixo)` (`libsecurity.prg:303-337`).
   - Se o LDAP retornar sucesso (`LDAP_SUCCESS = 0`): concede acesso se `nTipoAut=1`, ou se `nTipoAut=2` **e** o
     usuário estiver listado na régua `_ACESSO_GERENCIAL`; caso contrário código `"05"` — "Sem acesso gerencial" e
     mensagem **"Acesso negado.^Esta rotina requer acesso gerencial!"** (`libsecurity.prg:318-331`).
   - Se o LDAP retornar `LDAP_SERVER_DOWN` (81): mensagem de erro de comunicação com o servidor LDAP
     (`libsecurity.prg:332-334`).
4. **Se LDAP está inativo**: a senha é validada localmente comparando o valor cifrado (`LE_CRIPTO`) digitado
   contra `GANSENHA.SSENHA` (tipo 1) ou `GANSENHA.SGER` (tipo 2) (`libsecurity.prg:340-342`).
5. Se a senha confere, aplicam-se ainda as seguintes checagens de estado da conta, na ordem:
   - **Senha expirada**: se a senha cifrada for exatamente a senha-padrão inicial (`"VQcd"` = `LE_CRIPTO("FAST")`)
     **ou** se `(Data atual - GANSENHA.SDTULTALT) >= _PASSEXPIRATIONDAYS` (para tipo 1 ou 2) → código `"01"`
     (`libsecurity.prg:347-349`).
   - **Usuário bloqueado por desligamento/afastamento**: se o campo `SNOMEREAL` contiver as substrings
     `"DESLIG"`, `"DEMIT"`, `"DISPEN"`, `"DESPED"` ou `"LICENSA"` (case-insensitive) → código `"02"` e mensagem
     **"Acesso negado!^Usuario Bloqueado [02]."** (`libsecurity.prg:350-359`).
   - **Cadastro incompleto — nome vazio**: se `SNOMEREAL` estiver vazio → código `"02"`, mensagem **"Acesso
     negado!^Usuario com cadastro incompleto [02-NOME]."** (`libsecurity.prg:360-365`).
   - **Cadastro incompleto — filial vazia**: se `SFILIAL` estiver vazio → código `"02"`, mensagem **"Acesso
     negado!^Usuario com cadastro incompleto [02-FILIAL]."** (`libsecurity.prg:366-371`).
   - Caso nenhuma das condições acima se aplique, código de restrição `"00"` (autenticação bem-sucedida sem
     restrições) (`libsecurity.prg:372-373`).
6. Após sucesso, os dados de sessão (`Empresa`, `Filial`, `Nivel`, `Vendedor` — se `SCODIGO` começar com "V",
   `Netmail`, `Cargo`, `Email`) são carregados a partir do registro de `GANSENHA` (`libsecurity.prg:375-383`).
7. **Registro de último acesso**: em caso de sucesso, executa `UPDATE gansenha SET sdtult = SYSDATE WHERE sNome =
   ?` — grava a data/hora do último login bem-sucedido no campo `SDTULT` (**não confundir com `SDTULTALT`**, que é
   a data da última **alteração de senha**, usada para expiração) (`libsecurity.prg:280,384-386`).
8. Se a senha não confere: código `"04"` — "Senha Invalida"; mensagem depende do modo:
   - Com LDAP ativo: **"Falha na autenticacao do usuario!^Verifique o usuario e senha informados."** ou o erro
     LDAP específico (`libsecurity.prg:391-395`).
   - Sem LDAP: **"Senha invalida!"** (`libsecurity.prg:397`).

### Tabela de Códigos de Restrição (`CodRestricao`)

| Código | Significado | Fonte |
|---|---|---|
| `"00"` | Autenticado sem restrição | `libsecurity.prg:373` |
| `"01"` | Senha expirada (força troca) | `libsecurity.prg:233,348` |
| `"02"` | Usuário bloqueado (desligado/afastado ou cadastro incompleto) | `libsecurity.prg:355,361,367` |
| `"03"` | Usuário não encontrado/inexistente | `libsecurity.prg:295` |
| `"04"` | Senha inválida | `libsecurity.prg:388` |
| `"05"` | Sem acesso gerencial (modo LDAP, tipo 2) | `libsecurity.prg:326` |

Esses mesmos códigos são reexpostos como mensagens de erro de API (`api-authentication.prg:118-129` e
`api-authentication.prg:632-643`): `"password expired"` (01), `"access denied. check registration"` (02),
`"invalid username or password"` + opcionalmente `"LDAP inactive"` (03/04).

### Observação de Inconsistência — `IsAuthorized`

O método `SessionSecurity:IsAuthorized(nId_funcionalidade)` (`libsecurity.prg:533-554`) parece ser um esqueleto não
finalizado: para os IDs de funcionalidade 1 a 4 sempre retorna `.T.` (verdadeiro) e para qualquer outro valor
retorna `.F.`, sem consultar nenhuma tabela de permissões real. **[INFERÊNCIA: método aparentemente incompleto ou
placeholder — a autorização granular real observada no sistema é feita via consultas diretas à tabela GANSAFETY
(ver seção "Perfis de Acesso"), não por este método.]** Não reimplementar esta lógica ao pé da letra sem confirmar
com o time de negócio se ela é (ou não) utilizada em produção.

## Autenticação via API (App Vendedor / Mobile) — `api-authentication.prg`

Endpoint de autenticação usado pelo aplicativo móvel de vendedores (`getUserAuth(cJson)`,
`api-authentication.prg:7-328`). Recebe um JSON com `badge` (crachá, opcional), `login` **ou** `salesman` (código
do vendedor — quando informado sem login, o login é resolvido via `getLoginVendedor`), e `password` (obrigatório,
exceto quando `onlyTAC=true`, um modo que valida apenas se o TAC/loja está liberado sem senha).

1. Validação de payload: erros `"incorrect parameters"`, `"invalid badge"`, `"invalid login"`, `"invalid
   salesman"`, `"invalid password"`, `"missing password"` (`api-authentication.prg:44-93`).
2. Autenticação delegada a `SessionSecurity:Authenticate(1, .F.)` (tipo 1 = senha padrão, sem mensagens de tela)
   (`api-authentication.prg:114-129`), reaproveitando integralmente as regras descritas acima (LDAP, expiração,
   bloqueio etc.).
3. Após autenticado, retorna ao app: tabelas de preço vinculadas ao vendedor (`FTABVEN`), se o vendedor vende
   "Produtos Ouro" (regra por régua `_TAB_POL_REMUNERACAO`), tipo de vendedor (`AUTONOMO`/`TELEVENDAS`/`FASTSHOP`
   conforme a tabela de vendas), linhas de produto atendidas, dados cadastrais (nome, e-mail, cargo/`role`, grupo,
   filial) via `getDadosUsuario` (`api-authentication.prg:130-181`).
4. **Regra de bloqueio de autenticação por caixa aberto**: se a régua `_APPVEND_BLOQ_CXAUTH` contiver `"S"` e o
   vendedor (papel `VENDEDOR`) possuir algum caixa de loja (`TLOJSDO`) aberto em data diferente da atual, a
   autenticação é **recusada** com a mensagem: *"O caixa [N] da filial [F] esta aberto em data(s) diferente de
   hoje: ... Proceder com o fechamento do(s) caixa(s) antes da autenticacao."* (`api-authentication.prg:243-273`).
   Ou seja, existe uma regra de negócio adicional (além da autenticação de credenciais) que **impede login do
   vendedor caso haja pendência operacional de caixa não fechado**.
5. Para papel `GTE.LOJA`/`GTE.REGION`, retorna a lista de tabelas/lojas geridas (`SGANGER`/`FTAB_ACESS`) e também
   verifica pendência de expedição.

### Reset/Troca de Senha via API — `ResetPassWd(cJson)` (`api-authentication.prg:515-674`)

Suporta dois sub-fluxos, discriminados pelo campo `isReset` ("S"/"N"):

- **`isReset = "S"` (reset/esqueci minha senha)**: exige `email` no payload. Busca em `GANSENHA` o e-mail
  cadastrado do usuário (`sdeslig = 0`, ou seja, **usuário desligado não pode solicitar reset**), e caso encontrado
  insere uma solicitação assíncrona na fila `TBCHNPASS` (mesma fila usada pelo autoatendimento de terminal — ver
  seção seguinte) para processamento posterior por `desbloq_senha_2.prg`. Mensagem de sucesso: *"login resetado
  com sucesso"*; erro: `"login or email doesnt found"` (`api-authentication.prg:607-625`).
- **`isReset = "N"` (troca de senha autenticada)**: exige `password` (senha atual) e `newPassowd` (nova senha —
  *sic*, nome do campo tem erro de digitação no payload). Primeiro **reautentica** o usuário com a senha atual
  via `SessionSecurity:Authenticate(1, .F.)`; só então chama `ChangePassword(1, .T., @aErro, newPassowd)`, que
  aplica toda a política de senha (ver próxima seção) antes de efetivar a troca. Mensagens: *"A senha expirou,
  solicitar reset"*, *"Acesso não permitido"*, *"Login inválido ou senha incorreta"*, sucesso: *"A senha foi
  alterada com sucesso"* (`api-authentication.prg:626-651`).

## Troca de Senha e Política de Senha

### Fluxo `ChangePassword(nTipoAut, lAPI, aErro, cNewPassword)` (`libsecurity.prg:408-529`)

1. Em modo interativo (não-API), exibe primeiro a tela de política de senhas (`Mostra_Politica_Senhas`) e depois
   solicita **Nova Senha** e **Confirmação** (ambas mascaradas) (`libsecurity.prg:429,437-443`). Em modo API
   (`lAPI = .T.`), a nova senha vem diretamente do parâmetro `cNewPassword`, sem tela (`libsecurity.prg:444-447`).
2. Exige que as duas digitações sejam idênticas: se `cSenha1 == cSenha2`, valida a nova senha contra a política
   (`Regra_Politica_Senhas`) antes de perguntar confirmação; se as senhas digitadas não conferem entre si, mensagem
   **"Senha e confirmacao da senha nao conferem!"** (`libsecurity.prg:454-467`).
3. Pede confirmação explícita ao usuário: *"Confirma alteracao da senha GAN/GERENCIAL ?"* (texto varia conforme
   `nTipoAut`/LDAP) — em modo API essa confirmação é sempre implícita (`libsecurity.prg:469`).
4. **Se LDAP ativo**, a troca é replicada no Active Directory via `LDAP_ChangeOwnPassword` (usa a senha antiga e a
   nova); se o AD recusar por violação de política (`LDAP_CONSTRAINT_VIOLATION`, código 19), mensagem: *"A senha
   nao atende aos requisitos de seguranca!"* seguida do texto dinâmico de política obtido do próprio LDAP
   (`::MsgPoliticaPwd`, montado em `LoadParamLDAP`, ver abaixo) (`libsecurity.prg:471-497`).
5. Se (LDAP inativo) ou (LDAP ativo e sucesso), grava a nova senha cifrada em `GANSENHA.SSENHA` (tipo 1) ou
   `GANSENHA.SGER` (tipo 2): `UPDATE gansenha SET ssenha/sger = ? WHERE sNome = ?` (`libsecurity.prg:500-502`).
6. Para os tipos 1 e 2, **atualiza a data da última alteração de senha** (`UPDATE gansenha SET sdtultalt = SYSDATE
   WHERE snome = ?`) e **grava a senha (cifrada) no histórico** `INSERT INTO ultsenhas (senha, nome, dtultalt)
   VALUES (?, ?, SYSDATE)` (`libsecurity.prg:504-509`) — é este histórico que alimenta a regra de "não reutilizar
   senhas anteriores" (ver abaixo).

### Regras de Política de Senha — `Regra_Politica_Senhas(cSenha, cUsuario, nTipoAut, lApi, aErro)`

Implementada em `libsecurity.prg:874-940`, comentário original do autor identifica o projeto de origem:
*"RFS35964_001 - GAN Politica de Senhas - Reinaldo - REQ04"* (recorrente em todo o arquivo, indicando um projeto
específico de hardening de senhas). As regras são avaliadas em cascata (a primeira que falhar interrompe a
validação — `DO CASE`):

1. **Tamanho mínimo**: `Len(senha) < _PASSMINLENGHT` → mensagem **"Senha deve conter no minimo N caracteres!"**
   (interativo) ou erro de API `"Tamanho inválido para a senha nova"` (`libsecurity.prg:894-899`).
2. **Tamanho máximo**: `Len(senha) > LenPassword` (tamanho do campo, default 13 — vide `_SEG_LEN_PASSWORD`) →
   **"Senha nao deve conter mais que N caracteres!"** / erro de API idêntico ao anterior
   (`libsecurity.prg:900-906`).
3. **Deve conter ao menos uma letra** (`Tem_Letra`, verifica faixas ASCII A-Z e a-z,
   `libsecurity.prg:951-967`) → **"Senha deve conter no minimo uma Letra!"** (`libsecurity.prg:907-912`).
4. **Deve conter ao menos um número** (`Tem_Numero`, faixa ASCII 0-9, `libsecurity.prg:978-991`) → **"Senha deve
   conter no minimo um Numero!"** (`libsecurity.prg:914-919`).
5. **Deve conter ao menos um caractere especial** (`Tem_Caracter_Especial`: qualquer caractere que **não** seja
   letra nem dígito, `libsecurity.prg:1002-1017`) → **"Senha deve conter no minimo um caracter diferente de Letra
   e Numero!"** (`libsecurity.prg:921-926`).
6. **Não pode repetir senha já utilizada** — apenas para `nTipoAut` 1 ou 2 (senha padrão/gerencial GAN, não se
   aplica quando a checagem é feita só no LDAP): `Tem_Senha_ja_Utilizada(cSenha, cUsuario)` consulta a tabela
   `ULTSENHAS` filtrando pelo usuário, ordenada da mais recente para a mais antiga, e compara a senha cifrada
   informada contra as últimas `_PASSMAXAGE` senhas gravadas no histórico; se houver coincidência → **"Senha ja
   foi utilizada nas ultimas N alteracoes anteriores!"** (`libsecurity.prg:928-933,1020-1068`).
7. Se todas as verificações passam, a troca é aceita (`libsecurity.prg:935-937`).

O texto estático exibido na tela de política (`Mostra_Politica_Senhas`, `libsecurity.prg:1079-1091`) informa:
*"Deve conter: no minimo 8 caracteres, no maximo 13 caracteres, pelo menos: uma letra, um numero e um caractere que
nao seja letra e nao seja numero, nao sera permitido a utilizacao de uma senha ja utilizada nas ultimas 8 vezes"*.
**[INFERÊNCIA: esse texto é fixo/hardcoded na tela, mas os valores reais aplicados na validação vêm das réguas
`_PASSMINLENGHT`, `_SEG_LEN_PASSWORD` e `_PASSMAXAGE` — os números exibidos ao usuário podem ficar desatualizados
se essas réguas forem alteradas sem atualizar o texto da tela.]**

Quando a autenticação LDAP está ativa, a política real de senha (tamanho mínimo, histórico) é ditada pelo próprio
Active Directory: `LoadParamLDAP()` (`libsecurity.prg:559-646`) consulta `LDAP_QueryPolicyAttributes` para obter os
atributos `pwdMinLength` e `pwdInHistory` do domínio e monta dinamicamente uma mensagem de política
(`::MsgPoliticaPwd`) do tipo: *"A nova senha deve: Ter no minimo N caracteres / Nao ser igual a ultima senha (ou)
Nao ser igual as ultimas N senhas"* (`libsecurity.prg:620-631`).

## Bloqueio de Usuário

Existem **dois níveis distintos** de "bloqueio" no sistema, que não devem ser confundidos:

### 1. Bloqueio de Usuário Individual (implícito, por estado cadastral em `GANSENHA`)

Não existe um campo booleano único "usuário bloqueado" verificado no login — o bloqueio é **inferido** a partir de
três condições, todas resultando no código de restrição `"02"` (ver `Authenticate`, seção acima):
- O campo `GANSENHA.SNOMEREAL` contém uma das palavras `DESLIG`, `DEMIT`, `DISPEN`, `DESPED` ou `LICENSA`
  (`libsecurity.prg:350-354`). Rotinas administrativas (ex.: `apilg.prg:857-874`, ao processar desligamento de
  funcionário vindo do RH) efetivamente **sobrescrevem** `SNOMEREAL` com o literal `"DEMITIDO"` e ligam o campo
  booleano `GANSENHA.SDESLIG := .T.` quando a data de desligamento já passou — isso é o que efetivamente bloqueia
  o login desse usuário na prática (`apilg.prg:860-869`).
- `GANSENHA.SNOMEREAL` vazio (cadastro incompleto).
- `GANSENHA.SFILIAL` vazio (cadastro incompleto).

Além disso, várias consultas usam diretamente o campo `SDESLIG` (booleano) para excluir usuários desligados de
listagens/operações (ex.: `getLoginVendedor`, `getCodVendedor`, `RetVendedor_autonomo` em
`api-authentication.prg:395-455` ordenam por `sdeslig` para priorizar o registro ativo; `ResetPassWd` exige
`sdeslig = 0` para permitir reset de senha via e-mail — `api-authentication.prg:610-615`).

### 2. Bloqueio Global do Sistema ("GAN Bloqueado")

Função `GanBloqueado(nArquivoBloqueio)` (`libintegra.prg:16133-16143`) — **não é um bloqueio de usuário**, mas um
**kill-switch de sistema inteiro**: verifica a existência física de um arquivo de sinalização (`gan.bloq` ou
`gan2.bloq`) no diretório de trabalho do servidor. Se o arquivo existir, rotinas críticas recusam operar (ex.:
`apilg.prg:150-156` aborta o processamento da fila de integração de RH com a mensagem de log `"Gan Bloqueado"`;
`libsecurity.prg:1198-1199`, dentro de `LoginEspelho`, recusa a cópia de acessos entre logins retornando
`"GAN Bloq"`). Este é tipicamente ativado durante manutenções/emergências ("Golden Friday" é citado no comentário
de origem — pico de Black Friday). Na reimplementação Java, este mecanismo equivale a um *feature flag* / *circuit
breaker* de manutenção geral, não a uma trava de conta de usuário.

### Autoatendimento de Desbloqueio de Senha (`desbloq_senha_1.prg`, `desbloq_senha_2.prg`, `desbloq_senha_3.prg`)

Fluxo assíncrono de "esqueci minha senha" por terminal, usado tanto pelo usuário final quanto por suporte:

**`desbloq_senha_1.prg`** — tela de solicitação (`function desbloq_senha_1`, linhas 10-93):
- Exige que o solicitante se autentique primeiro (`oSession:GetAuthentication(1, .T., ..., .F.)`) — ou seja, **o
  próprio usuário deve saber sua senha atual, ou ao menos passar pela mesma tela de login, para poder solicitar o
  reset** (`desbloq_senha_1.prg:60-61`).
- **Restrição de grupo**: usuários do grupo/cargo `VENDEDOR` **não podem usar esta rotina** — mensagem
  **"Usuario nao autorizado, grupo ou cargo esta configurado como VENDEDOR"** (`desbloq_senha_1.prg:64-65`). Isso
  sugere que vendedores usam outro canal (o app mobile, via `api-authentication.prg:ResetPassWd`) para reset de
  senha.
- Oferece 3 opções: desbloqueio de senha do **Unix/AIX**, do **GAN**, ou **ambas** (`desbloq_senha_1.prg:70-72`).
- Usuário **desligado ou demitido não pode solicitar reset**: mensagem **"Usuario encontra-se com status de
  Desligado ou Demitido.^Nao sera permitido o Reset!"** (`desbloq_senha_1.prg:107-108`).
- Determina para onde a nova senha será enviada, com hierarquia de decisão (`ListaGerente_Desbloq`,
  `desbloq_senha_1.prg:227-336`):
  - Se o cargo tiver e-mail cadastrado e o cargo estiver na régua `_CARGO_EMAIL`, ou se o usuário tiver e-mail
    próprio cadastrado (`GANSENHA.SEMAIL`), a senha pode ser enviada diretamente ao e-mail do próprio solicitante
    (mediante confirmação) — restrito a domínios `@fastshop.com.br` ou `br.ibm.com`
    (`desbloq_senha_1.prg:404-436`, função `SolicitaEmail`).
  - Caso contrário, o usuário escolhe um **gerente aprovador** de uma lista, que receberá a nova senha por e-mail
    (ou Net-mail interno, se o gerente não tiver e-mail configurado). A lista de gerentes elegíveis depende do
    perfil do solicitante:
    - Usuário "Master" (nível `GANSENHA.SNIVEL` iniciando em `"0"`) → lista todos os usuários desse nível
      (`MontaListaMaster`).
    - Cargo `GTE.GER.OP` ou `GER.REGION` → lista definida pela régua `_GGERALOPER` (excluindo o próprio usuário).
    - Demais usuários com vínculo em `SGANGER` → lista definida pela régua `_GREGIONAL` (excluindo quem já está
      em `_GGERALOPER`).
    - Grupo `ADM_LOJA`, `CAIXA`, `CONF_LOJA`, `CONFERENTE` ou `VENDEDOR` (raramente chega aqui, dado o bloqueio
      acima) → gerentes vinculados à mesma filial via `SGANGER`.
    - Grupos de estoque/CD (`ASS_TEC`, `ASSADMEST*`, `AUXADM*`, `ESTOQUISTA` etc.) → lista de coordenadores de CD.
    - Grupos de instalação (`INSTALADOR`, `MTZ_INSTA`, `TEC_NIO`, `COORD_INS*`) → lista de coordenadores de
      instalação.
    - Demais casos → gerentes/gestores/diretores da mesma filial (`scargo LIKE 'GER%'/'GTE%'/'%DIRETOR%'`).
  - Usuários desligados/demitidos são sempre excluídos das listas de aprovadores (`BuscarUsuarios`,
    `desbloq_senha_1.prg:384-401`).
- A solicitação é registrada na tabela `TBCHNPASS` (`nome, tipo, email, gerente, sessao, data, hora`), com `tipo=1`
  para Unix/AIX e `tipo=2` para GAN (`desbloq_senha_1.prg:184-192`).
- Mensagem final: **"Solicitacao de desbloqueio de senha efetuada com sucesso!^Sua senha estara disponivel em ate
  5 minutos no e-mail informado."** (ou "no Netmail do gerente selecionado") (`desbloq_senha_1.prg:194-200`) — ou
  seja, o processamento real é assíncrono (processado por outro job, não em tempo real).

**`desbloq_senha_2.prg`** — job/batch que processa a fila `TBCHNPASS` (registros com `dataat is null`, ou seja,
ainda não atendidos), evitando execução concorrente (`IsRunning("desbloq_senha_2.xhb")`)
(`desbloq_senha_2.prg:1-16`):
- Para `tipo=1` (senha GAN): gera senha temporária com `geraGanSenhaTemporariaGan()` (8 caracteres, mistura de
  letras maiúsculas/dígitos com um caractere especial entre `.`, `-`, `_` em posição aleatória,
  `desbloq_senha_2.prg:161-201`); se LDAP ativo, propaga o reset também ao LDAP
  (`ResetUserPasswordLDAP`) antes de gravar em `GANSENHA.SSENHA`; envia a senha por e-mail ao usuário ou ao
  gerente aprovador, conforme o registro de origem.
- Para `tipo=2` (senha Unix/AIX): gera senha temporária com `geraSenhaTemporaria()` (regras semelhantes, porém
  usa faixa ASCII diferente) e executa o script externo `/usr/local/bin/clpasswd.sh <usuario> <senha>` via
  `__run()` para efetivamente trocar a senha do sistema operacional (`desbloq_senha_2.prg:107-119`) — **isto é uma
  integração com o SO/AIX, fora do escopo de aplicação GAN**, mas relevante para entender que o "desbloqueio"
  cobre também contas de sistema operacional, não apenas a aplicação.
- Marca o registro como atendido (`UPDATE tbchnpass SET dataat=?, horaat=? WHERE sr_recno=?`).
- Em caso de falha, envia e-mail de falha: *"Ocorreu uma falha na inicializacao da sua senha do GAN/Unix. Por
  favor, entre em contato com o Suporte de TI"*.

**`desbloq_senha_3.prg`** — tela de consulta/auditoria (somente leitura) das solicitações registradas em
`TBCHNPASS`, filtrável por período e/ou usuário, exibindo data/hora da solicitação e do atendimento
(`desbloq_senha_3.prg:1-111`). Não implementa regra de negócio adicional além de relatório.

## Perfis de Acesso / Autorização (GANSAFETY / GANSAFEMOD / Alçada)

O GAN não usa "papéis" (roles) nomeados de forma centralizada como em um RBAC clássico; em vez disso, combina
vários mecanismos concorrentes:

### 1. Matriz de Permissões por Rotina — `GANSAFETY` / `GANSAFEMOD`

Vista em detalhe em `ss_gan_menu_perfil.prg` (função `Gan1`, e por analogia `Gan9`, ambas rotinas administrativas
do "MENU PERFIL"). A estrutura de menus do GAN é hierárquica (Módulo → Submenu nível 1 → nível 2 → nível 3), e cada
"folha" da árvore de menu corresponde a uma chave em `GANSAFETY`:

- Chave de busca em `GANSAFETY`: `login (10) + módulo (1 caractere) + nível1 (2 dígitos) [+ nível2 (2 dígitos)
  [+ nível3 (2 dígitos)]]` (`ss_gan_menu_perfil.prg:869-951` e além).
- Campo `GANSAFETY.YPER` define o **tipo de permissão concedida** para aquele item de menu, com apenas 3 valores
  possíveis: `"C"` = Completo, `"I"` = Incluir/Alterar, `"V"` = Visualizar. Ausência de registro = "Bloqueado"
  (sem acesso) (`ss_gan_menu_perfil.prg:875,899-912`).
- Ao conceder um acesso, o operador registra também `YUSER`/`YAPROV` (usuário que concedeu/aprovou), `YDT` (data)
  e `YGRP` (grupo do usuário beneficiado, copiado de `GANSENHA.SGRP` no momento da concessão)
  (`ss_gan_menu_perfil.prg:902-911`).
- Existe uma tabela paralela, `GANSAFEMOD`, com a mesma granularidade de chave (módulo+níveis) mas **sem** o login
  — serve para **bloquear uma rotina inteira para todos os usuários independentemente de suas permissões
  individuais** (`GANSAFEMOD.MBLOQUEIO = .T.`); quando bloqueado dessa forma, a interface exibe **"Rotina bloqueada
  para utilizacao"** e nem mesmo permite conceder acesso a ela (`ss_gan_menu_perfil.prg:865-873,890,929-949`).
  Alguns itens de menu são marcados como bloqueio incondicional diretamente no código (hardcoded callback
  `{ || Alert( "Bloqueio incondicional" ) } }` — `ss_gan_menu_perfil.prg:690,796` — ou "Procedimento bloqueado" —
  `ss_gan_menu_perfil.prg:695-697`), indicando funcionalidades descontinuadas mas ainda presentes na estrutura de
  menu.
- A concessão/exclusão de acesso é sempre feita por um operador (via este menu administrativo), mediante
  confirmação explícita (`Alert("Confirma exclusao do acesso", {"Sim","Nao"})` para revogar, ou escolha do tipo
  `"Completo"/"Incluir/Alterar"/"Visualizar"` para conceder) (`ss_gan_menu_perfil.prg:892-912`). Não há
  auto-atendimento — apenas administração manual.

### 2. Escopo Geográfico/Organizacional — `SGANGER` e `FTAB_ACESS`

- `SGANGER` vincula um `GUSUARIO` (login) a uma ou mais combinações de filial (`GFIL`) e tabela de vendas
  (`GTAB`), definindo por quais lojas/tabelas aquele usuário (tipicamente um gerente) tem responsabilidade de
  gestão — usado tanto na autorização de rotinas gerenciais (`ss_gan_menu_perfil.prg:239-329`,
  `Liberar_gerente_loja`) quanto para resolver a lista de lojas geridas retornada à API mobile
  (`api-authentication.prg:277-298`, campo `manages`).
- `FTAB_ACESS` grava, por login, a string de tabelas de venda acessíveis (`ATAB`) e a linha do vendedor
  (`ALINHA`), usada como alternativa a `SGANGER` para o papel `GTE.LOJA`/gerência não-regional.

### 3. Nível Hierárquico / "Alçada" — `GANSENHA.SNIVEL`, `SGRP`, `SCARGO`

A função `CargoAlcada(cUsuario)` (`ganlib1.prg:67456-67520`) resolve um código de **alçada** (nível de autoridade)
de uma letra a partir dos dados cadastrais do usuário, usado em outras rotinas de negócio (aprovações, limites de
desconto etc., fora do escopo desta análise) — mas relevante como taxonomia de perfil:
- `"A"` — padrão/vendedor (`SCARGO == "VENDEDOR"`), ou fallback default se nenhuma outra regra aplicar.
- `"G"` — Gerente de Loja (`SGRP == "GER_LOJA"`), Coordenador de E-commerce (`SCARGO == "COORD.ECOM"`) ou Gerente
  Corporativo (`SGRP == "GTE_CORP"`).
- `"D"` — Diretoria/nível máximo: `GANSENHA.SNIVEL == "0"` ("usuário Master").
- `"R"` — usuário pertencente à lista regional definida pela régua `_gregional` (união de `GTE.REGION` +
  `GTE.GER.OP`).
- `"N"` — variante "negócio" (mesma lista, ramo de código aparentemente duplicado/legado —
  **[INFERÊNCIA: o código de `cAlcada == "N"` usa a mesma variável `_gregional` do ramo "R" logo acima, o que
  parece ser um bug ou código morto — nunca alcançável já que a condição "R" já teria sido satisfeita antes]**,
  `ganlib1.prg:67494-67501`).

O campo `GANSENHA.SNIVEL` iniciando em `"0"` ("nível Master") é o critério mais forte de superusuário observado no
código — aparece tanto em `CargoAlcada` quanto na hierarquia de aprovadores de reset de senha
(`desbloq_senha_1.prg:63,112,231`, onde `lMaster := left(gansenha->snivel, 1) == "0"`).

### 4. Autorização Pontual / Aprovação Gerencial em Tempo Real

Função `AutorizacaoPontual(cRegua)` (`libsecurity.prg:1535-1548`) implementa um padrão de "confirmação por
supervisor": abre uma caixa de diálogo pedindo login e senha **gerencial** (`GetAuthentication(2, ...)`, tipo 2 =
`GANSENHA.SGER`) de um aprovador, e só concede a autorização pontual se, além de autenticado, o login informado
constar na lista de usuários autorizados na régua informada como parâmetro (`cRegua`) — i.e., é uma dupla
verificação: "a pessoa sabe a senha gerencial" **e** "a pessoa está na lista de aprovadores daquela função
específica". Padrão reutilizável para qualquer operação sensível do sistema que exija aprovação pontual de um
superior, sem a necessidade de logout do usuário atual.

### 5. Cópia/Espelhamento de Acessos entre Usuários — `IgualaLogin` / `LoginEspelho`

Rotina administrativa (`libsecurity.prg:1093-1502`) que **copia integralmente o perfil de acesso de um login "DE"
para um login "PARA"**, tipicamente usada quando um funcionário assume a posição de outro (promoção, substituição,
etc.). Copia/realoca em uma única operação transacional: réguas específicas do usuário (`GANREGUA`), permissões
`GANSAFETY`, vínculos `SGANGER`, tabelas de vendas `FTABVEN`/`LIBVEND`, grupos `MGRUPO`, acesso FTP `FTPUSERS`,
flag de "troca empresa" e Net-mail em `GANSENHA`, e limites de margem OTB. Cada execução:
- Requer que o sistema **não** esteja em modo "GAN Bloqueado" (`libsecurity.prg:1198-1199`).
- Grava um **log de auditoria em arquivo texto** (`log/<login>_iguala_<data>_<hora>`) contendo IP de origem do
  operador, usuário operador, e-mail, número de chamado (obrigatório, exceto no fluxo específico "MENUGERENTE"),
  login de referência ("espelho") e todos os dados antes/depois copiados (`libsecurity.prg:1237-1493`).
- Alerta explicitamente se os cargos de origem e destino forem diferentes: **"ATENCAO - CARGOS DIFERENTES -
  NECESSITA PLANO DE ACAO"** (`libsecurity.prg:1236`) — ou seja, o sistema permite a operação mesmo com cargos
  diferentes, mas exige reconhecimento humano do risco.
- Também insere um registro em `LOGDATA` para rastreabilidade central (`libsecurity.prg:1492`).

### 6. Outras Concessões Pontuais em `ss_gan_menu_perfil.prg` (Menu Perfil)

Rotina administrativa `ss_gan_menu_perfil` (`ss_gan_menu_perfil.prg:17-100`) agrega, entre outras, as seguintes
operações de segurança sobre `GANSENHA` (cada uma grava log via `GravaLog`):
- **Troca Empresa** (`Troca_Empresa`, linhas 108-173): liga/desliga um marcador `"*"` sufixo em
  `GANSENHA.SFILIAL`, que autoriza o usuário a alternar entre empresas/filiais no sistema.
- **Liberar Gerente de Loja** (`Liberar_gerente_loja`, linhas 182-525): concede a um login todas as permissões
  típicas de gerente para uma filial (exige que o cargo/grupo do usuário já contenha "GER"/"GTE"/"GERENTE"),
  recriando os vínculos em `SGANGER`, `FTAB_ACESS`, `FTABVEN`, `LIBVEND`, `RHVENDED`, além de réguas de
  visualização de margem (`_VERMARGEMRETER`), acesso gerencial (`_ACESSO_GERENCIAL`) e liberação de checklist de
  trocas (`_ADMLIBTROCAS`).
- **Enviar NETMAIL** (linhas ~534+): liga/desliga o campo booleano `GANSENHA.SNETMAIL`.
- **Resetar Senha da Simulação de Preço** (`Senha_simulacao`, linhas 1420-1470): reseta o campo
  `FTABDLOJ.TDSENHA` para o mesmo valor de `GANSENHA.SSENHA` do usuário — mensagem: *"Senha de simulacao resetada
  para a mesma senha do GAN 1; Avise o usuario"*. Trata-se de uma senha secundária, específica de uma tela de
  simulação de preços de loja, desacoplada da senha de login principal.

*(Nota de escopo: `ss_gan_menu_plantao.prg` e `ss_gan_menu_pendcx.prg` são menus operacionais de plantão de TI —
tratam de pendências de caixa, TEF, notas fiscais, estoque — e não contêm regras de login/senha/perfil além do
padrão de autenticação de entrada no menu (`gansenha->(dbSeek(sen_nome))`, `ss_gan_menu_plantao.prg:57-60`) e de
bloqueio de **cliente/fornecedor** — campos `SCADGER.RBLOQ`/`RBLOQ_PG` — que é uma regra de crédito/cobrança, não
de segurança de usuário, e portanto fora do escopo deste documento.)*

## Cadastro/Provisionamento de Usuário via Integração de RH — `apilg.prg`

`apilg.prg` é um serviço batch (fila MQ) que sincroniza o cadastro de funcionários vindos do sistema de RH
("LG") para o GAN, criando/atualizando `SCADGER` (cadastro geral de pessoa) e `GANSENHA` (credenciais). Regras de
segurança relevantes:

1. **Senha inicial de todo usuário novo**: `"FAST"`, cifrada (`GanSenha->ssenha := le_cripto("FAST")`), o que —
   como demonstrado na seção de criptografia — força a expiração/troca no primeiro login (comparação com a
   constante `"VQcd"`) (`apilg.prg:774-780`).
2. **Grupo padrão**: se o cargo do funcionário for elegível a "vendedor" (`LetterType == "V"` na interface de RH),
   o campo `GANSENHA.SGRP` é definido como `"VENDEDOR"`; caso contrário, mantém o valor anterior (ou vazio, se
   novo) (`apilg.prg:777`).
3. **Geração de código de usuário/vendedor**: `Gera_Cod_Func(cTipofunc)` gera um novo código sequencial prefixado
   por `"V"` (vendedor) ou `"G"` (demais funcionários), calculado como o maior código existente + 1 dentre
   `SCADGER`, `GANSENHA` e `FTABVEN` (`apilg.prg:246-277`).
4. **Desligamento automático**: quando a interface de RH indica `DismissedDate` (data de desligamento) e essa
   data já é `<=` hoje, o usuário correspondente em `GANSENHA` é marcado como demitido: `SSENHA := "APILG"`
   (⚠ nota: aqui a senha é sobrescrita com o literal `"APILG"` **sem** passar por `LE_CRIPTO`, inconsistente com o
   restante do sistema — **[INFERÊNCIA: possível bug — a senha gravada não está cifrada no mesmo formato usado no
   login, o que efetivamente tornaria essa senha "impossível de bater" em qualquic comparação com senha cifrada,
   reforçando o bloqueio, mas por acidente de implementação e não por design explícito]**), `STTY := "vn:" +
   código`, `SNOMEREAL := "DEMITIDO"`, `SDESLIG := .T.`, `SGER := "APILG"` (`apilg.prg:857-869`). Esse é o
   mecanismo efetivo de "bloqueio automático por desligamento" mencionado na seção de Bloqueio.
5. **E-mail de notificação**: ao criar ou alterar um funcionário, envia e-mail para uma lista configurada na régua
   `_EMAIL_LGXGAN` com o assunto **"** USUARIO NOVO CADASTRADO NO GAN **"**, contendo nome, cargo e código gerado
   (`apilg.prg:792-814`).
6. Toda a operação é protegida pelo checkpoint de sistema `GanBloqueado()` (aborta se o sistema estiver em
   manutenção) e registra logs detalhados passo a passo em `LOG_APILG_GAN` (via `Gera_Log_APIGAN`) — útil para
   auditoria/troubleshooting mas não é regra de negócio de segurança em si.

## Alteração de E-mail Cadastral — `cad_email_gansenha.prg`

Rotina de autoatendimento para o próprio usuário (ou, mediante autorização, para terceiros) alterar o e-mail
cadastrado em `GANSENHA.SEMAIL`:

1. Exige autenticação prévia do solicitante como o próprio login do SO (`getenv("LOGNAME")`), via
   `SessionSecurity:GetAuthentication(1, .T., ..., .F.)` (`cad_email_gansenha.prg:12-17`).
2. **Usuários autorizados** (login constante na régua `_desenv` — desenvolvedores — ou na régua específica
   `_RH_CAD_EMAIL_GANSEN`, criada conforme comentário do código para atender ao chamado *"SR11410703"*) podem
   escolher **qualquer** login GAN para editar o e-mail; demais usuários só podem editar o próprio e-mail
   (`cad_email_gansenha.prg:23-47`).
3. O endereço informado é **sempre normalizado para o domínio corporativo**: o usuário digita apenas a parte local
   do e-mail, e o sistema concatena obrigatoriamente o sufixo `"@fastshop.com.br"` (removendo `@` residual se o
   usuário o tiver digitado) — não é possível cadastrar e-mail de outro domínio por esta tela
   (`cad_email_gansenha.prg:57-76`). Mensagem de confirmação: *"Confirma alteracao para e-mail: <email>?"*; sucesso:
   *"Alteracao de e-mail efetuada com sucesso!"*.

*(Nota: a rotina de reset de senha via app mobile, `ResetPassWd` com `isReset="S"`, tem uma validação de domínio
mais permissiva perceptível em outro ponto do código — `SolicitaEmail` em `desbloq_senha_1.prg:404-436` aceita
`@fastshop.com.br` **ou** `@br.ibm.com` — provável resquício de suporte terceirizado via IBM.)*

## Usuário de Treinamento — `ger_user_treina.prg`

Job diário (`GravaJob("ger_user_treina")`, executa uma vez por dia) restrito ao **ambiente de treinamento**
(`AreaSistema("treinamento")`; aborta silenciosamente se rodar em qualquer outro ambiente,
`ger_user_treina.prg:22-24`), que recria diariamente um usuário fixo `"TREINA"`:
- Senha nova e aleatória todo dia: 3 letras minúsculas + 2 dígitos (`ger_user_treina.prg:30-31`), cifrada com
  `LE_CRIPTO` normalmente.
- Perfil fixo de vendedor (`SGRP := "VENDEDOR"`, código de vendedor fixo `"V999999"`, crachá `999999`), com um
  conjunto extenso hardcoded de permissões `GANSAFETY` pré-definidas (linhas 122-165) e permissões de caixa
  (`TLOJAUT`) para a filial `"01"` (linhas 191-215).
- Ao final, envia por e-mail a senha do dia para `treinamento@fastshop.com.br` e `eagles_brasil@fastshop.com.br`
  (`ger_user_treina.prg:221-231`) — mecanismo de distribuição da senha diária do ambiente de treinamento/demo.

## Rotinas de Segurança de Sistema Operacional (fora da aplicação GAN, mas relacionadas)

Estas rotinas não mexem em `GANSENHA`, mas fazem parte do mesmo domínio de "login/senha" por gerenciarem contas de
sistema operacional (Unix/AIX) usadas para acesso a terminal/servidor, e foram incluídas no escopo solicitado:

- **`altpwdhp.prg`** — ferramenta restrita a desenvolvedores/suporte (réguas `_desenv`/`_suporte`; recusa com
  **"Acesso nao permitido!"** para os demais, `altpwdhp.prg:11-17`) para trocar a senha de um usuário no HP-UX,
  chamando `sudo passwd <usuário>` via shell (`altpwdhp.prg:54-56`). Antes de trocar, confere se o login existe no
  arquivo `/etc/passwd` (copiado via `sudo cat`) e exibe o nome do usuário (parseado do campo GECOS) para
  confirmação humana antes de agir (`altpwdhp.prg:73-108`).
- **`ctrl_login.prg`** — utilitário administrativo com duas funções: (1) consultar se um login Unix de 8
  caracteres está disponível, comparando contra o `/etc/passwd` importado; (2) gerar uma planilha CSV de sugestões
  de login (regra de composição: primeiro nome + iniciais dos sobrenomes, no máximo 8 caracteres, com fallback
  para "nome + inicial de um sobrenome" se colidir) para todos os funcionários do GAN que ainda não têm login Unix
  atribuído, e enviá-la por e-mail para cadastro manual em outro sistema de RH ("HP")
  (`ctrl_login.prg:70-165`). Ignora explicitamente funcionários com "DEMITIDO" no nome
  (`ctrl_login.prg:100,112`).
- **`ctrl_login1.prg`** — **rotina desativada**: todo o código está comentado (bloco `/* ... */`) e a única linha
  ativa é `Alert("Rotina desativada!")` (`ctrl_login1.prg:1-4`). Pelo comentário de cabeçalho (*"Bruno Pereira -
  09/08/2019 - RFS 36907 - Projeto Oracle - Aumentado campo para 2 caracteres"*), foi desativada durante o projeto
  de migração para Oracle e substituída por `ctrl_login.prg` (que contém lógica equivalente, porém ativa e com
  ajustes de tamanho de campo). **Não precisa ser portada para Java** além de eventual nota histórica.

## Rotinas Desativadas / Obsoletas

- **`atualiza_gansenha.prg`** — desativada (`Alert("Rotina desativada!")`, única linha ativa). O código comentado
  mostra que ela existia para **replicar os dados de `GANSENHA` (Oracle) para um arquivo DBF local** (`
  gansenha.dbf`), campo a campo, incluindo `SSENHA` (a senha cifrada) — um mecanismo de cache/espelho local que
  se tornou desnecessário após a migração do GAN para Oracle como banco único (mesmo comentário de projeto "RFS
  36907 - Projeto Oracle" aparece aqui). **Nenhuma regra de negócio ativa a portar.**

## Resumo de Mensagens de Erro/Alerta Literais (para paridade de UX/API)

| Mensagem literal | Contexto | Fonte |
|---|---|---|
| `Usuario nao encontrado!` | Login não existe em GANSENHA | `libsecurity.prg:297` |
| `Acesso negado.^Esta rotina requer acesso gerencial!` | LDAP ok, mas sem direito gerencial | `libsecurity.prg:329` |
| `Acesso negado!^Usuario Bloqueado [02].` | Usuário desligado/afastado | `libsecurity.prg:358` |
| `Acesso negado!^Usuario com cadastro incompleto [02-NOME].` | Nome vazio | `libsecurity.prg:364` |
| `Acesso negado!^Usuario com cadastro incompleto [02-FILIAL].` | Filial vazia | `libsecurity.prg:370` |
| `Falha na autenticacao do usuario!^Verifique o usuario e senha informados.` | Falha LDAP genérica | `libsecurity.prg:392` |
| `Senha invalida!` | Senha incorreta (sem LDAP) | `libsecurity.prg:397` |
| `Senha " + tipo + " expirada!^Sera necessario informar uma nova senha.` | Senha expirada, ao logar | `libsecurity.prg:235` |
| `Acesso negado!^A senha " + tipo + " precisa ser modificada.` | Falhou ao forçar troca | `libsecurity.prg:240` |
| `Acesso negado!^Numero maximo de tentativas esgotado.` | Estourou tentativas na tela | `libsecurity.prg:256` |
| `Senha e confirmacao da senha nao conferem!` | Nova senha != confirmação | `libsecurity.prg:467` |
| `A senha nao atende aos requisitos de seguranca!` + política dinâmica | Violação de política no LDAP | `libsecurity.prg:489,753` |
| `Senha deve conter no minimo N caracteres!` | Política — tamanho mínimo | `libsecurity.prg:896` |
| `Senha nao deve conter mais que N caracteres!` | Política — tamanho máximo | `libsecurity.prg:902` |
| `Senha deve conter no minimo uma Letra!` | Política — letra | `libsecurity.prg:909` |
| `Senha deve conter no minimo um Numero!` | Política — número | `libsecurity.prg:916` |
| `Senha deve conter no minimo um caracter diferente de Letra e Numero!` | Política — especial | `libsecurity.prg:923` |
| `Senha ja foi utilizada nas ultimas N alteracoes anteriores !` | Política — histórico | `libsecurity.prg:930` |
| `Usuario nao autorizado, grupo ou cargo esta configurado como VENDEDOR` | Bloqueio de rotina p/ vendedor | `desbloq_senha_1.prg:65` |
| `Usuario encontra-se com status de Desligado ou Demitido.^Nao sera permitido o Reset!` | Reset recusado p/ desligado | `desbloq_senha_1.prg:108` |
| `Solicitacao de desbloqueio de senha efetuada com sucesso!^...` | Confirmação de solicitação assíncrona | `desbloq_senha_1.prg:195,198` |
| `Rotina bloqueada para utilizacao` | GANSAFEMOD.MBLOQUEIO ativo | `ss_gan_menu_perfil.prg:890,949,1009` |
| `Acesso nao permitido!` | Fora da lista `_desenv`/`_suporte` | `altpwdhp.prg:15` |
| `password expired` / `access denied. check registration` / `invalid username or password` / `LDAP inactive` | Erros de API mobile | `api-authentication.prg:120-127,634-641` |
| `A senha expirou, solicitar reset` / `Acesso não permitido` / `Login inválido ou senha incorreta` | Erros de API — troca de senha | `api-authentication.prg:634-638` |
| `login resetado com sucesso` / `A senha foi alterada com sucesso` | Sucesso de API | `api-authentication.prg:622,649` |
| `login or email doesnt found` | Reset de API sem correspondência | `api-authentication.prg:624` |

## Principais Riscos e Observações para a Reimplementação em Java/Spring Security

1. **Criptografia de senha reversível (LE_CRIPTO) deve ser abandonada.** Nunca reimplementar o algoritmo de
   cifra de César "self-keyed". Usar BCrypt/Argon2 com salt. Isso implica uma estratégia de migração/rehash das
   senhas existentes (ex.: decifrar uma vez no momento do próximo login bem-sucedido e regravar com hash forte).
2. **A senha inicial de contas provisionadas automaticamente é literal e previsível (`"FAST"`)** — ainda que o
   sistema force a troca no primeiro uso, isso é uma janela de exposição conhecida; ao reimplementar, considerar
   gerar senha temporária aleatória por usuário (como já é feito no fluxo de reset — `geraGanSenhaTemporariaGan`)
   em vez de uma constante fixa.
3. **Não existe bloqueio de conta persistente por excesso de tentativas de senha** — o contador de tentativas
   (`_SEG_NRO_TENTATIVAS`) é apenas de sessão de tela; ao errar N vezes, a tela fecha, mas nada impede uma nova
   tentativa imediata (nova chamada da rotina). Se o requisito de negócio for manter esse comportamento, está
   documentado; se o objetivo do time for endurecer a segurança, este é candidato natural a virar um bloqueio
   temporário real (ex.: lockout de N minutos) no Spring Security.
4. **O parâmetro `_PASSMAXAGE` na verdade controla quantidade de senhas no histórico, não idade máxima** —
   atenção ao nomear o equivalente em Java para não repetir a ambiguidade.
5. **A autorização granular por tela (GANSAFETY/GANSAFEMOD) é um modelo de ACL por usuário e por nó de menu**, não
   um RBAC por papel nomeado — ao portar para Spring Security, recomenda-se mapear isso para uma estrutura de
   permissões (`GrantedAuthority`) granulares por recurso/rota equivalente ao "módulo+nível1+nível2+nível3",
   preservando os 3 níveis de acesso (Completo/Incluir-Alterar/Visualizar) como uma enumeração de escopo por
   permissão, e o "bloqueio incondicional" (GANSAFEMOD) como uma flag de feature-toggle independente do usuário.
6. **Dois "tipos de senha" coexistem por usuário** (`SSENHA` padrão e `SGER` gerencial) mais uma senha
   independente de simulação de preço (`FTABDLOJ.TDSENHA`) — ao desenhar o modelo Java, decidir explicitamente se
   esses continuam como credenciais paralelas do mesmo usuário (ex.: MFA/step-up authentication para operações
   gerenciais) ou se serão modelados como reautenticação com o mesmo mecanismo central.
7. **Regra de bloqueio de login por caixa de loja aberto** (`api-authentication.prg`, régua
   `_APPVEND_BLOQ_CXAUTH`) é uma regra de negócio operacional acoplada à autenticação — decidir se deve permanecer
   acoplada ao login ou ser separada como uma validação pós-login/pré-operação no novo sistema.
8. **Bloqueio "GAN Bloqueado" é um kill-switch de arquivo em disco no servidor de aplicação legado** — não faz
   sentido portar como arquivo físico em uma arquitetura Java/cloud; recomenda-se modelar como *feature flag*
   central (ex.: tabela de configuração, ou serviço de configuração dinâmica) consultado por todas as rotinas
   críticas de escrita/integração.
