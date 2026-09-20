package br.com.fastshop.gan.cadastros;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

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
 */
@SpringBootApplication
public class GanCadastrosApplication {

    public static void main(String[] args) {
        SpringApplication.run(GanCadastrosApplication.class, args);
    }
}
