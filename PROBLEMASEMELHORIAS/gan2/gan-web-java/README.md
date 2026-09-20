# gan-cadastros

Prova de conceito da reescrita em **Java (Spring Boot)** do módulo **Cadastros** do sistema
GAN (ERP legado em xHarbour/Harbour da Fast Shop S.A.).

Este projeto é o resultado do **primeiro ciclo completo** do pipeline de reescrita:

| Fase | O quê | Onde |
|---|---|---|
| 1 | Modelo de dados (194 tabelas, engenharia reversa do código-fonte) | [`docs-claude/data-model/`](../docs-claude/data-model/) |
| 2 | Regras de negócio (lidas diretamente do código, não só nomes de campo) | [`docs-claude/business-rules/00-cadastros-indice.md`](../docs-claude/business-rules/00-cadastros-indice.md) |
| 3 | Este código | aqui |

## Escopo desta primeira versão

Em vez de gerar 14 entidades rasas (todas as tabelas do domínio Cadastros da Fase 1), este
projeto prioriza **profundidade sobre amplitude**: 6 entidades centrais, com as regras de
negócio documentadas na Fase 2 de fato implementadas, testadas e citando a fonte legada em
cada decisão de design.

**Implementado:**
- `Pessoa` (SCADGER) — cadastro de cliente/fornecedor/transportadora
- `Empresa` (GANEMP) — empresa/filial
- `Usuario` + `HistoricoSenha` (GANSENHA + ULTSENHAS) — login e política de senha
- `Cidade`, `MunicipioIbge`, `CepEndereco` (SCADCID, SCADIBGE, SCADDNE) — geografia/CEP
- Validação real de CPF/CNPJ (dígito verificador) — o legado só validava formato
- Consolidação dos 4 mecanismos de bloqueio de crédito do legado num único estado (`CreditoService`)
- Política de senha idêntica à documentada (8-13 caracteres, letra+número+especial, sem reuso das últimas 8)
- Autenticação JWT + BCrypt (substitui a cifra reversível `LE_CRIPTO` do legado — achado 🔴 da Fase 2)
- API REST: cadastro/consulta/bloqueio/desbloqueio de pessoa, busca de CEP, login, troca de senha

**Deliberadamente fora desta primeira versão** (ver comentários `// Escopo` nos próprios
arquivos para o raciocínio completo de cada corte):
- `SCADGERE`/`SCADGERC` (endereços de entrega alternativos, e-mails/contatos adicionais)
- `ECADMOV`/`ECADREP`/`ECADECF`/`ECADNCM`/`CHAMADOCRM`/`CONHEC` (as 8 tabelas restantes da Fase 1)
- Integração real com SAP/RM/e-commerce (documentada na Fase 2, não implementada — precisa de
  contrato de integração real, não só a regra de negócio)
- Criação automática de cidade via API dos Correios (mudança de comportamento de 2026,
  aguardando confirmação do time de negócio — ver `CepService`)
- Perfis de acesso/alçada completos (`GANSAFETY`/`GANSAFEMOD`) — hoje só um `grupo` simples vira role

## Decisões de design que precisam de validação do time de negócio antes de produção

1. **`StatusCadastro`** (`CreditoService`) — consolida os 4 mecanismos de bloqueio do legado
   (manual, inadimplência, SPC/Serasa, interestadual) num único campo com ordem de precedência
   explícita. O legado permitia que esses 4 estados coexistissem; se isso for necessário na
   prática, o modelo precisa virar um relacionamento 1:N antes de ir para produção. Ver javadoc
   de `StatusCadastro` e `CreditoService`.
2. **Migração de senhas existentes** — como `LE_CRIPTO` é uma cifra reversível (não um hash),
   não é possível "re-hashear" as senhas do legado para BCrypt sem primeiro decifrá-las. Uma
   rotina de migração one-off precisa decidir entre (a) decifrar e re-hashear, ou (b) forçar
   troca de senha no primeiro login. Não decidido aqui — ver `Usuario`/`UsuarioService`.
3. **Precisão de campos monetários** (`limiteCredito`, `aliquotaIcms`/`aliquotaIss`) — o legado
   nunca teve DDL disponível para confirmar escala/precisão exata (ver Fase 1); usados valores
   por convenção, a confirmar com o time financeiro antes de migrar dados reais.

## Como rodar

Este ambiente de geração **não tinha Maven instalado**, então o build completo (`mvn`) não pôde
ser executado aqui. Em vez disso, o código foi verificado montando manualmente um classpath a
partir de um repositório Maven local já presente na máquina (`~/.m2`) e usando `javac`/`java`
diretamente:

- **40 das 44 classes principais** compilaram sem erro contra Spring Boot 3.3.4 / Spring
  Security 6.3.3 / Hibernate 6 / Jakarta EE reais. As 4 restantes (`JwtService` e as 3 que
  dependem dela) usam a biblioteca `jjwt`, que não estava cache local — revisadas manualmente
  contra a API documentada da versão 0.12.x, mas não compiladas nesta sessão.
- **Os 24 testes unitários passaram**, de verdade (não só compilaram) — cobrindo o algoritmo de
  CPF/CNPJ, a política de senha e, principalmente, a máquina de estados de `CreditoService`
  (incluindo o caso "bloqueio automático não sobrescreve bloqueio manual").

Para rodar localmente com Maven:

```bash
mvn clean test        # roda os testes (perfil H2 em memória, sem precisar do Oracle)
mvn spring-boot:run   # sobe a API em http://localhost:8080 (Swagger em /swagger-ui.html)
```

Para conectar no Oracle real (schema legado, durante a migração incremental):

```bash
export SPRING_PROFILES_ACTIVE=oracle
export GAN_DB_URL=jdbc:oracle:thin:@//host:porta/servico
export GAN_DB_USER=...
export GAN_DB_PASSWORD=...
export GAN_JWT_SECRET=...   # gerar um segredo real, nunca usar o valor de dev do application.yml
mvn spring-boot:run
```

(A migration `db/migration-oracle/` ainda não existe — precisa ser escrita e validada contra o
schema Oracle real antes desse perfil funcionar; o schema H2 em `db/migration/` é só para
desenvolvimento/CI.)

## Próximos passos sugeridos

1. Rodar `mvn clean test` de verdade num ambiente com Maven, para pegar qualquer detalhe que a
   verificação manual por classpath não cobriu (ex.: comportamento de `@DataJpaTest`/Flyway).
   Nenhum teste de integração com o `ApplicationContext` do Spring foi escrito ainda — só testes
   unitários puros.
2. Resolver as 3 decisões de design listadas acima com o time de negócio.
3. Se o pipeline se provar satisfatório, aplicar o mesmo processo (Fase 1 → Fase 2 → Fase 3) ao
   próximo módulo — ver `docs-claude/business-rules/` para os módulos já documentados
   (Fiscal Saída) e possíveis próximos (Trocas/Devoluções, Estoque, Vendas/PDV/Comissões).
