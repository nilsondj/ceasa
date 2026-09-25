package br.com.fastshop.gan.cadastros;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Ponto de entrada da reescrita do módulo Cadastros do sistema GAN.
 *
 * <p>Este é o resultado do primeiro ciclo completo do pipeline documentação → código:
 * <ol>
 *   <li>Fase 1 — modelo de dados: docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md</li>
 *   <li>Fase 2 — regras de negócio: docs-claude/business-rules/00-cadastros-indice.md (+ 01a/01b/01c/01d)</li>
 *   <li>Fase 3 — este código</li>
 * </ol>
 * Ver README.md deste projeto para o que foi implementado, o que foi deliberadamente
 * simplificado/deferido, e quais achados de segurança/consistência exigem decisão do time de
 * negócio antes de produção.
 *
 * <p><b>Correção estrutural</b>: {@code @SpringBootApplication}, sem mais, restringe o
 * component/entity/repository scan padrão do Spring Boot ao pacote da classe anotada e seus
 * subpacotes — {@code br.com.fastshop.gan.cadastros.*}. Como o projeto cresceu para onze módulos
 * em pacotes irmãos ({@code br.com.fastshop.gan.estoque}, {@code .trocas}, {@code .catalogo},
 * {@code .vendas}, {@code .financeiro}, {@code .precos}, {@code .integracoes},
 * {@code .listacasamento}, {@code .fiscalsaida}, {@code .fiscalentrada}), o escopo padrão deixava
 * todos eles **invisíveis ao Spring em tempo de execução** — nenhum {@code @Service}/
 * {@code @RestController}/{@code @Entity}/{@code JpaRepository} desses módulos seria registrado
 * como bean, apesar de todos compilarem e os testes unitários (que instanciam serviços
 * diretamente, sem subir o {@code ApplicationContext}) passarem normalmente. As três anotações
 * abaixo ampliam o escopo para {@code br.com.fastshop.gan} (a raiz comum a todos os módulos).
 */
@SpringBootApplication
@ComponentScan(basePackages = "br.com.fastshop.gan")
@EntityScan(basePackages = "br.com.fastshop.gan")
@EnableJpaRepositories(basePackages = "br.com.fastshop.gan")
public class GanCadastrosApplication {

    public static void main(String[] args) {
        SpringApplication.run(GanCadastrosApplication.class, args);
    }
}
