package br.com.fastshop.gan.assistenciatecnica.repository;

import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FichaTecnicaRepository extends JpaRepository<FichaTecnica, Long> {

    Optional<FichaTecnica> findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaFalse(
            Integer empresa, String filial, String codigoProduto, String numeroSerie);

    Optional<FichaTecnica> findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaTrue(
            Integer empresa, String filial, String codigoProduto, String numeroSerie);
}
