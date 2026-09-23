package br.com.fastshop.gan.financeiro.repository;

import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LiberacaoCreditoRepository extends JpaRepository<LiberacaoCredito, Long> {

    Optional<LiberacaoCredito> findByEmpresaAndFilialAndNumeroDocumentoAndSerie(
            Integer empresa, String filial, String numeroDocumento, String serie);
}
