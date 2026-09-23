package br.com.fastshop.gan.fiscalentrada.repository;

import br.com.fastshop.gan.fiscalentrada.domain.ControleIcmsSt;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ControleIcmsStRepository extends JpaRepository<ControleIcmsSt, Long> {

    Optional<ControleIcmsSt> findByCnpjFornecedorAndNumeroNotaFiscalAndDataEmissaoNotaAndCodigoProduto(
            String cnpjFornecedor, String numeroNotaFiscal, LocalDate dataEmissaoNota, String codigoProduto);
}
