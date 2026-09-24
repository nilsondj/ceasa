package br.com.fastshop.gan.rh.ponto.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code RHAFASTAM} — período de afastamento de um funcionário, usado para bloquear
 * o acesso ao sistema com prioridade sobre a checagem de ponto (`TAC_Sistema_Liberado`). Ver
 * {@code AcessoTacService} e
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.6.
 */
@Entity
@Table(name = "afastamento")
@Getter
@Setter
@NoArgsConstructor
public class Afastamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cracha", nullable = false, length = 10)
    private String cracha;

    @Column(name = "data_inicio", nullable = false)
    private LocalDate dataInicio;

    @Column(name = "data_fim")
    private LocalDate dataFim;

    @Column(name = "motivo", length = 100)
    private String motivo;

    public boolean vigenteEm(LocalDate data) {
        return !dataInicio.isAfter(data) && (dataFim == null || !dataFim.isBefore(data));
    }
}
