package com.creactiva.iatutoreduadmin.finance.application;

import com.creactiva.iatutoreduadmin.finance.domain.Wallet;
import com.creactiva.iatutoreduadmin.finance.domain.WalletMovement;

import java.util.List;

/** Saldo del monedero junto con sus movimientos. */
public record WalletStatement(Wallet wallet, List<WalletMovement> movements) {
}
