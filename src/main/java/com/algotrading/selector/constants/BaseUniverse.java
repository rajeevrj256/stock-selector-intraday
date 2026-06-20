package com.algotrading.selector.constants;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Liquid base universe: Nifty 100 constituents + core F&O stocks.
 * Update this list quarterly to match actual index composition.
 * Source: NSE India (https://www.nseindia.com/products-services/indices-nifty100-index)
 */
public final class BaseUniverse {

    private BaseUniverse() {}

    public static final List<String> NIFTY_100 = Collections.unmodifiableList(Arrays.asList(
            // Nifty 50 core
            "RELIANCE", "TCS", "HDFCBANK", "ICICIBANK", "INFY",
            "HINDUNILVR", "ITC", "SBIN", "BHARTIARTL", "KOTAKBANK",
            "LT", "AXISBANK", "ASIANPAINT", "MARUTI", "BAJFINANCE",
            "HCLTECH", "SUNPHARMA", "WIPRO", "ULTRACEMCO", "TITAN",
            "ADANIENT", "ADANIPORTS", "POWERGRID", "NTPC", "TECHM",
            "NESTLEIND", "BAJAJFINSV", "ONGC", "TATAMOTORS", "JSWSTEEL",
            "COALINDIA", "DIVISLAB", "DRREDDY", "CIPLA", "HDFCLIFE",
            "BPCL", "TATACONSUM", "BRITANNIA", "HEROMOTOCO", "INDUSINDBK",
            "SBILIFE", "APOLLOHOSP", "GRASIM", "HINDALCO", "TATASTEEL",
            "EICHERMOT", "BAJAJ-AUTO", "UPL", "LTIM", "TATAPOWER",
            // Nifty Next 50 / Nifty 100 additions
            "SIEMENS", "DLF", "HAVELLS", "GODREJCP", "PIDILITIND",
            "DABUR", "MARICO", "BERGERPAINTS", "SRF", "ICICIGI",
            "ICICIPRULI", "MCDOWELL-N", "CHOLAFIN", "TORNTPHARM", "TRENT",
            "SHREECEM", "AMBUJACEM", "LUPIN", "ALKEM", "MUTHOOTFIN",
            "BALKRISIND", "CUMMINSIND", "OFSS", "MPHASIS", "PERSISTENT",
            "COFORGE", "NAUKRI", "ZOMATO", "IRCTC", "HAL",
            "BEL", "DIXON", "POLYCAB", "ASTRAL", "LICI",
            "PNB", "CANBK", "BANKBARODA", "FEDERALBNK", "IDFCFIRSTB",
            "AUBANK", "MAXHEALTH", "FORTIS", "CROMPTON", "VOLTAS",
            "PAGEIND", "TATACOMM", "RVNL", "IRFC", "MOTHERSON",
            // High-liquidity F&O additions
            "VEDL", "NMDC", "SAIL", "RECLTD", "PFC",
            "NHPC", "SJVN", "IOC", "HINDPETRO", "GAIL",
            "ADANIGREEN", "ADANIPOWER", "TORNTPOWER", "CESC", "TATAELXSI","Meesho"
    ));

}
