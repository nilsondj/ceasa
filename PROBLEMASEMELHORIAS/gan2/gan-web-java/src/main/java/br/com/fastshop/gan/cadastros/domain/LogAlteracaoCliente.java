package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code LOG_CLI} no legado — auditoria de alterações de cadastro de
 * cliente. Ver {@code LogAlteracaoClienteService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 3.
 *
 * <p><b>Escopo desta primeira versão</b>: cobre o gatilho de bloqueio/desbloqueio (o mais usado e
 * o único com bugs confirmados na Fase 2 — ver correções deliberadas em
 * {@code LogAlteracaoClienteService}). Mudança de status de Pessoa Jurídica e sincronização de
 * Lista de Casamento — os outros dois gatilhos que já geravam log no legado — não são portados
 * ainda; ver README.
 */
@Entity
@Table(name = "log_alteracao_cliente")
@Getter
@Setter
@NoArgsConstructor
public class LogAlteracaoCliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pessoa_codigo", nullable = false, length = 20)
    private String pessoaCodigo;

    @Column(nullable = false, length = 60)
    private String campo;

    @Column(name = "valor_anterior", length = 250)
    private String valorAnterior;

    @Column(name = "valor_novo", length = 250)
    private String valorNovo;

    @Column(nullable = false, length = 60)
    private String usuario;

    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;

    /** Equivalente ao "fluxo" da tabela do legado (bloqueio/desbloqueio via API, mudança de
     *  status PJ, sincronização de Lista de Casamento). */
    @Column(nullable = false, length = 40)
    private String origem;
}
