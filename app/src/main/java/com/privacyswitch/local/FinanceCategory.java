package com.privacyswitch.local;
import java.util.Locale;
import java.util.regex.Pattern;
final class FinanceCategory {
 private FinanceCategory(){}
 private static final String[] PACKAGES={
  "com.bankid.bus","se.swedbank","se.bankgirot.swish","se.seb","com.nordea","se.nordea","com.handelsbanken","se.handelsbanken","se.avanza","com.avanza","com.nordnet","se.nordnet","com.klarna","com.revolut","com.paypal","com.transferwise","com.westernunion","com.coinbase","com.binance","com.kraken","com.tradingview","com.google.android.apps.walletnfcrel","com.samsung.android.spay","com.samsung.android.spayfw","com.stripe","com.venmo","com.squareup.cash","com.ica.banken","se.icabanken","se.skandia","se.lansforsakringar","com.danskebank","com.lunar","com.etoro","com.trading212","com.interactivebrokers","com.monzo","com.n26","com.curve","com.bunq","com.wealthsimple","com.riverty","com.afterpay"
 };
 private static final Pattern TERMS=Pattern.compile("(^|[^\\p{L}\\p{N}])(bank|banken|banking|mobilbank|mobilebank|bankid|swish|finance|financial|finans|payment|payments|betalningar|betala|wallet|plånbok|credit|kredit|brokerage|investing|investments|insurance|försäkring|crypto|cryptocurrency|bitcoin|stocks|trading|budget|bankkonto)([^\\p{L}\\p{N}]|$)",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 private static final Pattern BRANDS=Pattern.compile("(^|[^\\p{L}\\p{N}])(swedbank|sparbankerna|nordea|seb|handelsbanken|avanza|nordnet|klarna|revolut|paypal|wise|western union|lunar|skandia|länsförsäkringar|icabanken|riverty|coinbase|binance|trading 212|etoro)([^\\p{L}\\p{N}]|$)",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 static boolean matches(String pkg,String label){String p=pkg.toLowerCase(Locale.ROOT);for(String prefix:PACKAGES)if(p.equals(prefix)||p.startsWith(prefix+"."))return true;return TERMS.matcher(p).find()||TERMS.matcher(label).find()||BRANDS.matcher(label).find();}
}
