package br.com.fastshop.gan.fiscalentrada.repository;

import br.com.fastshop.gan.fiscalentrada.domain.NotaFiscalEntrada;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotaFiscalEntradaRepository extends JpaRepository<NotaFiscalEntrada, Long> {

    Optional<NotaFiscalEntrada> findByEmpresaAndFilialAndDocumentoInterno(
            Integer empresa, String filial, Long documentoInterno);

    /** Candidatos para a checagem de duplicidade de {@code Reg_NF_Estoq} — mesmo fornecedor, não canceladas. */
    List<NotaFiscalEntrada> findByFornecedorCodigoAndCanceladaFalse(String fornecedorCodigo);
}
