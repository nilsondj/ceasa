package br.com.fastshop.gan.parametros.celular.repository;

import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanoCelularRepository extends JpaRepository<PlanoCelular, PlanoCelular.Chave> {
}
