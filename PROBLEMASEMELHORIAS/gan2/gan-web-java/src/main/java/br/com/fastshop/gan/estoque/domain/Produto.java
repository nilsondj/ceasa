package br.com.fastshop.gan.estoque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a MAT/ECADMAT no legado — cadastro central de produtos.
 * Ver docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md#mat.
 *
 * <p>Escopo desta primeira versão: apenas os campos necessários para o módulo de Estoque
 * funcionar (identificação, descrição, status). O cadastro completo de produto (dimensões,
 * custos de reposição, garantia estendida, ~50+ campos do legado) fica para quando o domínio
 * "Catálogo de Produtos" (Fase 1, data-model/05) ganhar sua própria Fase 2 de regras de negócio.
 */
@Entity
@Table(name = "produto")
@Getter
@Setter
@NoArgsConstructor
public class Produto {

    @EmbeddedId
    private ProdutoId id;

    @Column(name = "descricao", nullable = false, length = 53)
    private String descricao;

    /** MAT.MTIP: "P" = produto simples, "A" = conjunto/kit. */
    @Column(name = "tipo_item", length = 1)
    private String tipoItem = "P";

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    @Column(name = "fora_de_linha", nullable = false)
    private boolean foraDeLinha = false;
}
