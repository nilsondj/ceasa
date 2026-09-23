package br.com.fastshop.gan.fiscalentrada.repository;

import br.com.fastshop.gan.fiscalentrada.domain.RegraPiscoent;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegraPiscoentRepository extends JpaRepository<RegraPiscoent, Long> {

    Optional<RegraPiscoent> findByCfopAndLinhaAndProdutoAndTipoMovimentoAndSuframa(
            String cfop, String linha, String produto, String tipoMovimento, boolean suframa);
}
