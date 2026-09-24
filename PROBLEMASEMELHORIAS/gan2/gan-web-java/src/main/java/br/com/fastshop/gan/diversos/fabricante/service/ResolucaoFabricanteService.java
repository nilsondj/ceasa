package br.com.fastshop.gan.diversos.fabricante.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.fabricante.domain.Fabricante;
import br.com.fastshop.gan.diversos.fabricante.repository.FabricanteRepository;
import org.springframework.stereotype.Service;

/**
 * Resolve o nome do fabricante a partir do código do produto — equivalente ao padrão repetido em
 * `edi.prg` (`efabric->(DbSeek(Left(codigo,2)))`), usado na montagem do arquivo EDI de estoque. O
 * nome do fabricante é resolvido dinamicamente no momento da consulta, não congelado no cadastro
 * do produto. Ver docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 5.
 *
 * <p>A geração do arquivo EDI em si (layout pipe-delimited) não é portada nesta versão — ver
 * README.
 */
@Service
public class ResolucaoFabricanteService {

    private final FabricanteRepository repository;

    public ResolucaoFabricanteService(FabricanteRepository repository) {
        this.repository = repository;
    }

    public String resolverNomePorCodigoProduto(String codigoProduto) {
        if (codigoProduto == null || codigoProduto.length() < 2) {
            throw new RegraNegocioException("Codigo de produto invalido para resolucao de fabricante");
        }
        String codigoFabricante = codigoProduto.substring(0, 2);
        Fabricante fabricante = repository.findById(codigoFabricante)
                .orElseThrow(() -> new RegraNegocioException("Fabricante nao encontrado: " + codigoFabricante));
        return fabricante.getNome();
    }
}
