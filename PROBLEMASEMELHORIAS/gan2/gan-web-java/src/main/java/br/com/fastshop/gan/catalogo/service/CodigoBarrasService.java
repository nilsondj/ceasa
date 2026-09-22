package br.com.fastshop.gan.catalogo.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.catalogo.domain.CodigoBarras;
import br.com.fastshop.gan.catalogo.repository.CodigoBarrasRepository;
import br.com.fastshop.gan.estoque.domain.Produto;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro e validação de código de barras (EAN) — equivalente a {@code cadcodbar()}
 * (`ganlib2.prg:8002`) e às funções de dígito verificador de `ganlib1.prg`. Ver
 * docs-claude/business-rules/06a-cadastro-produto-mat.md, seção "EAN / Código de Barras".
 *
 * <p><b>Correção deliberada do achado 🔴/🟡 da Fase 2</b> — bug de checksum de EAN: o legado
 * tem duas funções de dígito verificador, {@code digean()} (com bug conhecido e documentado no
 * próprio código-fonte — comentário do autor: "a funcao DIGEAN esta errada! multiplicando os
 * pares.") e {@code digean2()} (versão corrigida). Apesar do bug ser conhecido, o gerador de
 * EAN interno {@code gera_ean()} continua usando a função errada. Esta reescrita usa
 * exclusivamente o algoritmo EAN-13 padrão (equivalente ao {@code digean2()} corrigido) tanto
 * para validar quanto para gerar — nunca replica {@code digean()}.
 */
@Service
public class CodigoBarrasService {

    /** ECADBAR.CODBARFS — prefixo fixo do EAN interno Fast Shop (`gera_ean()`, `ganlib1.prg:7357`). */
    private static final String PREFIXO_EAN_INTERNO = "78999999";

    private final CodigoBarrasRepository repository;

    public CodigoBarrasService(CodigoBarrasRepository repository) {
        this.repository = repository;
    }

    /**
     * Calcula o dígito verificador EAN-13 padrão (multiplicador ×3 nas posições pares, ×1 nas
     * ímpares, contadas da esquerda, sobre os 12 primeiros dígitos) — algoritmo correto,
     * equivalente ao {@code digean2()} do legado, nunca ao {@code digean()} com bug conhecido.
     *
     * @param doze os 12 primeiros dígitos do código (sem o dígito verificador)
     * @throws RegraNegocioException se {@code doze} não tiver exatamente 12 dígitos numéricos
     */
    public int calcularDigitoVerificador(String doze) {
        if (doze == null || doze.length() != 12 || !doze.chars().allMatch(Character::isDigit)) {
            throw new RegraNegocioException("Esperado exatamente 12 dígitos numéricos para calcular o dígito verificador EAN-13");
        }
        int soma = 0;
        for (int posicao = 0; posicao < 12; posicao++) {
            int digito = doze.charAt(posicao) - '0';
            // Posições 1-indexadas pares (2ª, 4ª, ...) têm peso 3; ímpares, peso 1.
            soma += (posicao % 2 == 0) ? digito : digito * 3;
        }
        return (10 - (soma % 10)) % 10;
    }

    /** Treze zeros passa matematicamente no checksum EAN-13 (soma zero → dígito esperado
     *  zero), mas não é um código de barras real — o legado rejeita esse valor explicitamente
     *  em {@code vdean2()} (`ganlib1.prg:7316-7326`), e esta reescrita replica a mesma exceção. */
    private static final String EAN_TREZE_ZEROS = "0000000000000";

    /** @return {@code true} se {@code ean13} tem 13 dígitos, não é "0000000000000", e o 13º
     *          dígito bate com {@link #calcularDigitoVerificador} sobre os 12 primeiros. */
    public boolean validarDigitoVerificador(String ean13) {
        if (ean13 == null || ean13.length() != 13 || !ean13.chars().allMatch(Character::isDigit)) {
            return false;
        }
        if (EAN_TREZE_ZEROS.equals(ean13)) {
            return false;
        }
        int esperado = calcularDigitoVerificador(ean13.substring(0, 12));
        int informado = ean13.charAt(12) - '0';
        return esperado == informado;
    }

    /** Gera um EAN interno Fast Shop de 13 dígitos: prefixo fixo + sequencial de 4 dígitos +
     *  dígito verificador correto (ao contrário de {@code gera_ean()} no legado). */
    public String gerarEanInterno(long sequencial) {
        if (sequencial < 0 || sequencial > 9999) {
            throw new RegraNegocioException("Sequencial de EAN interno deve estar entre 0 e 9999");
        }
        String doze = PREFIXO_EAN_INTERNO + String.format("%04d", sequencial);
        return doze + calcularDigitoVerificador(doze);
    }

    /**
     * Vincula um EAN a um produto, checando duplicidade nas duas direções — o legado nunca
     * checa apenas por EAN nem apenas por produto (seção "Duplicidade de EAN — regra central"),
     * porque a tabela permite teoricamente um produto sem EAN e um EAN sem produto até o
     * momento da vinculação.
     *
     * @throws RegraNegocioException se o EAN informado já pertence a outro produto, se o
     *         produto já tem outro EAN vinculado, ou se o dígito verificador é inválido
     */
    @Transactional
    public CodigoBarras cadastrarOuAtualizar(Produto produto, String codigoEan, String usuario) {
        if (!validarDigitoVerificador(codigoEan)) {
            throw new RegraNegocioException("Código EAN-13 inválido !!");
        }

        Optional<CodigoBarras> porEan = repository.findByCodigoEan(codigoEan);
        if (porEan.isPresent() && !porEan.get().getProduto().getId().equals(produto.getId())) {
            throw new RegraNegocioException("Código EAN-13 já utilizado pelo produto "
                    + porEan.get().getProduto().getId().getSku() + " !!");
        }

        Optional<CodigoBarras> porProduto = repository.findByProduto(produto);
        if (porProduto.isPresent() && !porProduto.get().getCodigoEan().equals(codigoEan)) {
            throw new RegraNegocioException("Produto já cadastrado com outro código de barras !");
        }

        CodigoBarras codigoBarras = porProduto.orElseGet(CodigoBarras::new);
        codigoBarras.setProduto(produto);
        codigoBarras.setCodigoEan(codigoEan);
        codigoBarras.setUsuario(usuario);
        if (codigoBarras.getDataCadastro() == null) {
            codigoBarras.setDataCadastro(LocalDateTime.now());
        }
        return repository.save(codigoBarras);
    }
}
