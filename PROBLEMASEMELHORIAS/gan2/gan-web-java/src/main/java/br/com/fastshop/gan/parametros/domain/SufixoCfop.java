package br.com.fastshop.gan.parametros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tabela de decisão configurável para os 3 últimos dígitos do CFOP por tipo de movimento —
 * equivalente à tabela {@code case} fixa de {@code Retorna_CfOP()} (`ganlib4.prg:38224-38473`),
 * mas parametrizada em vez de hardcoded no código-fonte. Ver {@code CfopService}.
 *
 * <p><b>Correção estrutural do bug [C3] da Fase 2</b>: o legado tinha o tipo de movimento
 * {@code "R2"} (devolução de venda) listado em <em>dois</em> blocos {@code case} diferentes — um
 * que ignorava substituição tributária (sempre alcançado primeiro, por ser o {@code do case}
 * anterior) e outro que a considerava corretamente (nunca alcançado). Aqui, a chave única
 * {@code (tipoMovimento, comSubstituicaoTributaria)} torna esse tipo de duplicidade
 * estruturalmente impossível — não há como {@code "R2"} ter dois sufixos conflitantes cadastrados
 * para o mesmo valor de {@code comSubstituicaoTributaria}.
 */
@Entity
@Table(name = "sufixo_cfop", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"tipo_movimento", "com_substituicao_tributaria"})
})
@Getter
@Setter
@NoArgsConstructor
public class SufixoCfop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tipo_movimento", nullable = false, length = 2)
    private String tipoMovimento;

    @Column(name = "com_substituicao_tributaria", nullable = false)
    private boolean comSubstituicaoTributaria;

    /** Três últimos dígitos do CFOP (ex.: {@code "102"}, {@code "403"}). */
    @Column(nullable = false, length = 3)
    private String sufixo;

    public SufixoCfop(String tipoMovimento, boolean comSubstituicaoTributaria, String sufixo) {
        this.tipoMovimento = tipoMovimento;
        this.comSubstituicaoTributaria = comSubstituicaoTributaria;
        this.sufixo = sufixo;
    }
}
