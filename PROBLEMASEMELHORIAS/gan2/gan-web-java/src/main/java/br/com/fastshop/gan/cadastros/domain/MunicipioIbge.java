package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a SCADIBGE no sistema legado — tabela auxiliar, praticamente somente-leitura,
 * usada para preencher o campo {@code cMunFG} exigido pela SEFAZ em NF-e/NFS-e.
 * Ver docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md#scadibge
 */
@Entity
@Table(name = "municipio_ibge")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MunicipioIbge {

    /** Código IBGE do município (7 dígitos). Equivale a SCADIBGE.CODIGO. */
    @Id
    @Column(name = "codigo", nullable = false, length = 7)
    private Integer codigo;

    @Column(name = "nome", length = 120)
    private String nome;

    @Column(name = "uf", length = 2)
    private String uf;
}
