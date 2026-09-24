package br.com.fastshop.gan.parametros.celular.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FCOMCEL} — comissão de habilitação de plano de celular, com vigência. Ver
 * {@code DesativarPlanoService} e docs-claude/business-rules/08b-tabela-preco-celular.md, seção
 * "FTABCEL".
 */
@Entity
@Table(name = "comissao_habilitacao_celular")
@Getter
@Setter
@NoArgsConstructor
public class ComissaoHabilitacaoCelular {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "operadora", nullable = false, length = 10)
    private String operadora;

    @Column(name = "tipo_plano_operadora", nullable = false, length = 12)
    private String tipoPlanoOperadora;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    @Column(name = "data_fim")
    private LocalDate dataFim;

    @Column(name = "hora_fim")
    private LocalTime horaFim;

    public ComissaoHabilitacaoCelular(String operadora, String tipoPlanoOperadora) {
        this.operadora = operadora;
        this.tipoPlanoOperadora = tipoPlanoOperadora;
    }
}
