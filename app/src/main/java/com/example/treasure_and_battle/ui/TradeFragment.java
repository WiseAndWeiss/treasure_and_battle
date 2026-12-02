package com.example.treasure_and_battle.ui;

import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.drawable.TreasureStyleDrawable;
import com.example.treasure_and_battle.utils.GameAssetIcons;
import com.example.treasure_and_battle.utils.RandomUtils;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.item.EquipmentManager;
import com.example.treasure_and_battle.manager.item.ItemManager;
import com.example.treasure_and_battle.manager.item.TradeService;
import com.example.treasure_and_battle.manager.item.TradeService.Offer;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.ItemType;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.gem.GemItem;
import com.example.treasure_and_battle.model.item.material.MaterialItem;
import com.example.treasure_and_battle.model.merchant.MerchantConfig;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class TradeFragment extends Fragment {

    public static final String TAG = "TradeFragment";

    private static final int MERCHANT_COLUMNS = 4;
    private static final int MERCHANT_SLOT_COUNT = MERCHANT_COLUMNS * 2;

    private TextView tvGold;
    private TradeBagBottomController tradeBagBottom;
    @Nullable
    private RecyclerView rvMerchant;
    private int merchantSquareSizePx;
    private boolean merchantGridReady;
    @Nullable
    private MerchantAdapter merchantAdapter;

    private final List<Offer> listings = new ArrayList<>();
    private MerchantConfig.Type merchantType = null;
    private final Random merchantRng = new Random();

    @NonNull
    Character tradeCharacter() {
        return PlayerCharacterHolder.getOrCreate(requireContext());
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_trade, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        tvGold = view.findViewById(R.id.tv_trade_gold);
        view.findViewById(R.id.btn_trade_back).setOnClickListener(v ->
                requireActivity().getSupportFragmentManager().popBackStack());
        refreshGoldLabel();

        Bundle args = getArguments();
        if (args != null && args.containsKey("merchant_type")) {
            try {
                merchantType = MerchantConfig.Type.valueOf(args.getString("merchant_type"));
            } catch (IllegalArgumentException ignored) {
                merchantType = null;
            }
        }

        View bagSection = view.findViewById(R.id.trade_bag_bottom_section);
        tradeBagBottom = new TradeBagBottomController(this, bagSection);

        if (merchantType != null) {
            List<ItemType> filterTypes = MerchantConfig.getPlayerBagFilterTypes(merchantType);
            tradeBagBottom.setItemTypeFilter(filterTypes);
            tradeBagBottom.setCanSell(MerchantConfig.canSell(merchantType));
        }

        buildMerchantListings();

        rvMerchant = view.findViewById(R.id.rv_merchant);
        rvMerchant.setVisibility(View.INVISIBLE);
        rvMerchant.setHasFixedSize(true);
        rvMerchant.setLayoutManager(new GridLayoutManager(requireContext(), MERCHANT_COLUMNS));
        merchantAdapter = new MerchantAdapter();
        setupMerchantGridCellSizing();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (tradeBagBottom != null) {
            tradeBagBottom.reloadFromInventory();
        }
        if (tvGold != null) {
            refreshGoldLabel();
        }
    }

    private static int unitBuyPriceForListing(@NonNull Item sample) {
        return Math.max(1, Math.round(TradeService.unitSellPrice(sample) * 2.2f));
    }

    /** 固定 2×4 格：动态生成商人商品 */
    private void buildMerchantListings() {
        listings.clear();

        if (merchantType != null) {
            buildDynamicMerchantListings();
        } else {
            buildDefaultMerchantListings();
        }

        if (listings.size() > MERCHANT_SLOT_COUNT) {
            listings.subList(MERCHANT_SLOT_COUNT, listings.size()).clear();
        }
    }

    private void buildDynamicMerchantListings() {
        EquipmentManager em = EquipmentManager.getInstance(requireContext());
        ItemManager im = ItemManager.getInstance(requireContext());
        List<MerchantConfig.MerchantSlot> slots = MerchantConfig.generateSlots(merchantType, merchantRng);

        for (MerchantConfig.MerchantSlot slot : slots) {
            Rarity rarity = slot.rarity;
            ItemType type = slot.itemType;
            int equipLevel = tradeCharacter().getLevel() + RandomUtils.getRandomInt(-3, 3);
            equipLevel = Math.max(1, equipLevel);

            if (type == ItemType.EQUIPMENT) {
                EquipItem eq = em.generateRandomEquip(equipLevel, rarity);
                if (eq != null) {
                    int price = unitBuyPriceForListing(eq);
                    listings.add(Offer.finiteStock(eq, price,
                            eq::deepCopy, 1));
                }
            } else if (type == ItemType.GEM) {
                GemItem gem = im.getRandomGemByRarity(rarity);
                if (gem != null) {
                    int price = unitBuyPriceForListing(gem);
                    int stock = 1 + merchantRng.nextInt(5);
                    final String gemId = gem.getId();
                    listings.add(Offer.finiteStock(gem, price,
                            () -> im.createGem(gemId), stock));
                }
            } else if (type == ItemType.CONSUMABLE) {
                ConsumableItem cons = im.getRandomConsumableByRarity(rarity);
                if (cons != null) {
                    int price = unitBuyPriceForListing(cons);
                    int stock = 1 + merchantRng.nextInt(8);
                    final String consId = cons.getId();
                    listings.add(Offer.finiteStock(cons, price,
                            () -> im.createConsumable(consId), stock));
                }
            }
        }
    }

    private void buildDefaultMerchantListings() {
        EquipmentManager em = EquipmentManager.getInstance(requireContext());
        ItemManager im = ItemManager.getInstance(requireContext());
        int equipLevel = tradeCharacter().getLevel() + RandomUtils.getRandomInt(-3, 3);
        equipLevel = Math.max(1, equipLevel);

        addEquipListing(em, 1001, equipLevel, Rarity.COMMON, 1);
        addEquipListing(em, 4001, equipLevel, Rarity.COMMON, 1);
        addEquipListing(em, 3001, equipLevel, Rarity.COMMON, 1);

        // 消耗品（consumable_config.json）
        addConsumableListing(im, "potion_hp_small", 30);
        addConsumableListing(im, "potion_mp_small", 30);
        addConsumableListing(im, "potion_hp_medium", 20);

        // 材料（material_config.json）
        addMaterialListing(im, "slime_gel_common", 99);
        addMaterialListing(im, "wolf_fang", 99);

        if (listings.size() > MERCHANT_SLOT_COUNT) {
            listings.subList(MERCHANT_SLOT_COUNT, listings.size()).clear();
        }
    }

    private void addConsumableListing(@NonNull ItemManager im, @NonNull String consumableId, int merchantStock) {
        ConsumableItem sample = im.createConsumable(consumableId);
        if (sample == null) {
            return;
        }
        sample.setCount(1);
        int price = unitBuyPriceForListing(sample);
        listings.add(Offer.finiteStock(sample, price,
                () -> im.createConsumable(consumableId), merchantStock));
    }

    private void addMaterialListing(@NonNull ItemManager im, @NonNull String materialId, int merchantStock) {
        MaterialItem sample = im.createMaterial(materialId);
        if (sample == null) {
            return;
        }
        sample.setCount(1);
        int price = unitBuyPriceForListing(sample);
        listings.add(Offer.finiteStock(sample, price,
                () -> im.createMaterial(materialId), merchantStock));
    }

    private void addEquipListing(EquipmentManager em, int templateId, int level, Rarity rarity, int shopStock) {
        EquipItem eq = em.generateEquip(templateId, level, rarity);
        if (eq == null) {
            return;
        }
        int price = unitBuyPriceForListing(eq);
        listings.add(Offer.finiteStock(eq, price,
                eq::deepCopy, shopStock));
    }

    void refreshGoldLabel() {
        if (tvGold == null) {
            return;
        }
        tvGold.setText("金币：" + tradeCharacter().getGold());
    }

    private void setupMerchantGridCellSizing() {
        if (rvMerchant == null) {
            return;
        }
        rvMerchant.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                applyMerchantGridCellSizeIfReady();
            }
        });
        scheduleMerchantGridCellSizeApply();
    }

    private void scheduleMerchantGridCellSizeApply() {
        if (rvMerchant == null) {
            return;
        }
        rvMerchant.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!applyMerchantGridCellSizeIfReady()) {
                    return true;
                }
                if (!merchantGridReady) {
                    merchantGridReady = true;
                    rvMerchant.getViewTreeObserver().removeOnPreDrawListener(this);
                    rvMerchant.requestLayout();
                    return false;
                }
                return true;
            }
        });
    }

    private boolean applyMerchantGridCellSizeIfReady() {
        if (rvMerchant == null || merchantAdapter == null) {
            return false;
        }
        int width = rvMerchant.getWidth()
                - rvMerchant.getPaddingLeft() - rvMerchant.getPaddingRight();
        int height = rvMerchant.getHeight()
                - rvMerchant.getPaddingTop() - rvMerchant.getPaddingBottom();
        if (width <= 0 || height <= 0) {
            return false;
        }

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int resolved = BagGridCellSizer.resolveMerchantSquareSizePx(dm, width, height);
        if (resolved <= 0) {
            return false;
        }

        boolean sizeChanged = resolved != merchantSquareSizePx;
        merchantSquareSizePx = resolved;
        merchantAdapter.setSquareSizePx(merchantSquareSizePx);

        if (rvMerchant.getAdapter() == null) {
            rvMerchant.setAdapter(merchantAdapter);
            rvMerchant.setVisibility(View.VISIBLE);
        } else if (sizeChanged) {
            merchantAdapter.notifyItemRangeChanged(0, merchantAdapter.getItemCount(), "CELL_SIZE");
        }
        return true;
    }

    private int dpToPx(int dp) {
        return BagGridCellSizer.dpToPx(getResources().getDisplayMetrics(), dp);
    }

    @Nullable
    private static String stockBadge(Offer offer) {
        if (offer.isSoldOut()) return "售罄";
        if (offer.hasInfiniteStock()) return offer.sample.canStack() ? "×∞" : null;
        int stock = offer.getStockRemaining();
        return offer.sample.canStack() || stock > 1 ? "×" + stock : null;
    }

    private void tryPurchaseWithQuantity(@NonNull Offer listing, int quantity) {
        TradeService.Result result = TradeService.buy(tradeCharacter(), listing, quantity);
        switch (result) {
            case SUCCESS:
                if (tradeBagBottom != null) tradeBagBottom.reloadFromInventory();
                refreshGoldLabel();
                if (merchantAdapter != null) {
                    int position = listings.indexOf(listing);
                    if (position >= 0) merchantAdapter.notifyItemChanged(position);
                }
                showFloatMsg("已购买 ×" + quantity + "（合计 " + ((long) listing.unitBuyPrice * quantity) + " 金）");
                return;
            case OUT_OF_STOCK:
                showFloatMsg(listing.isSoldOut() ? "已售罄" : "库存不足");
                return;
            case INSUFFICIENT_GOLD:
                showFloatMsg("金币不足");
                return;
            case NO_SPACE:
                showFloatMsg("背包空间不足");
                return;
            case TOTAL_OVERFLOW:
            case INVALID_QUANTITY:
                showFloatMsg("购买数量无效");
                return;
            default:
                showFloatMsg("商品暂时不可购买");
        }
    }

    private void promptPurchase(@NonNull Offer listing) {
        if (listing.isSoldOut()) {
            showFloatMsg("已售罄");
            return;
        }
        if (!listing.sample.canStack()) {
            tryPurchaseWithQuantity(listing, 1);
            return;
        }
        int maxQ = TradeService.maxPurchasable(tradeCharacter(), listing);
        if (maxQ <= 0) {
            showFloatMsg("金币不足或背包空位不足");
            return;
        }
        showBuyQuantityDialog(listing, maxQ);
    }

    private void showBuyQuantityDialog(@NonNull Offer listing, int maxQty) {
        View root = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_merchant_buy_quantity, null);
        TextView tvName = root.findViewById(R.id.tv_buy_item_name);
        TextView tvInfo = root.findViewById(R.id.tv_buy_unit_and_stock);
        TextView tvQty = root.findViewById(R.id.tv_buy_quantity);
        TextView tvTotal = root.findViewById(R.id.tv_buy_total);
        SeekBar seek = root.findViewById(R.id.seek_buy_quantity);

        tvName.setText(listing.sample.getName());
        String stockStr = listing.hasInfiniteStock() ? "库存：充足（不限量）" : ("库存剩余：" + listing.getStockRemaining());
        tvInfo.setText("单价 " + listing.unitBuyPrice + " 金/个 · " + stockStr + " · 单格最多堆叠 " + listing.sample.getMaxStack());

        int safeMax = Math.max(1, maxQty);
        seek.setMax(safeMax - 1);
        seek.setProgress(0);

        Runnable refresh = () -> {
            int qty = seek.getProgress() + 1;
            tvQty.setText(String.valueOf(qty));
            tvTotal.setText("合计 " + ((long) listing.unitBuyPrice * qty) + " 金");
        };
        refresh.run();

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                refresh.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_Tb_ItemDetailDialog);
        builder.setView(root);
        AlertDialog dialog = builder.create();
        root.findViewById(R.id.btn_merchant_buy_cancel).setOnClickListener(v -> dialog.dismiss());
        root.findViewById(R.id.btn_merchant_buy_confirm).setOnClickListener(v -> {
            tryPurchaseWithQuantity(listing, seek.getProgress() + 1);
            dialog.dismiss();
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }
    }

    private class MerchantAdapter extends RecyclerView.Adapter<MerchantAdapter.Vh> {

        private int squareSizePx = ViewGroup.LayoutParams.WRAP_CONTENT;

        void setSquareSizePx(int squareSizePx) {
            this.squareSizePx = squareSizePx;
        }

        private int itemHeightPx() {
            if (squareSizePx <= 0) {
                return ViewGroup.LayoutParams.WRAP_CONTENT;
            }
            return BagGridCellSizer.merchantItemHeightPx(getResources().getDisplayMetrics(), squareSizePx);
        }

        private void applyCellLayoutParams(@NonNull Vh h) {
            if (squareSizePx <= 0) {
                return;
            }
            ViewGroup.LayoutParams itemLp = h.itemView.getLayoutParams();
            int targetHeight = itemHeightPx();
            if (itemLp instanceof RecyclerView.LayoutParams) {
                RecyclerView.LayoutParams p = (RecyclerView.LayoutParams) itemLp;
                if (p.height != targetHeight) {
                    p.height = targetHeight;
                    h.itemView.setLayoutParams(p);
                }
            }
            ViewGroup.LayoutParams squareLp = h.merchantSlotSquare.getLayoutParams();
            if (squareLp.width != squareSizePx || squareLp.height != squareSizePx) {
                squareLp.width = squareSizePx;
                squareLp.height = squareSizePx;
                h.merchantSlotSquare.setLayoutParams(squareLp);
            }
        }

        @NonNull
        @Override
        public Vh onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_merchant_cell, parent, false);
            int spacing = dpToPx(BagGridCellSizer.MERCHANT_CELL_SPACING_DP);
            int height = itemHeightPx();
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    height > 0 ? height : ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(spacing, spacing, spacing, spacing);
            row.setLayoutParams(params);
            return new Vh(row);
        }

        @Override
        public void onBindViewHolder(@NonNull Vh h, int position, @NonNull List<Object> payloads) {
            if (payloads.isEmpty()) {
                onBindViewHolder(h, position);
                return;
            }
            for (Object payload : payloads) {
                if ("CELL_SIZE".equals(payload)) {
                    applyCellLayoutParams(h);
                }
            }
        }

        @Override
        public void onBindViewHolder(@NonNull Vh h, int position) {
            applyCellLayoutParams(h);
            Offer listing = listings.get(position);
            Item item = listing.sample;
            boolean stackSale = listing.sample.canStack();
            h.price.setText(stackSale ? (listing.unitBuyPrice + " 金/个") : (listing.unitBuyPrice + " 金"));

            if (item instanceof EquipItem) {
                EquipItem eq = (EquipItem) item;
                h.level.setVisibility(View.VISIBLE);
                h.level.setText("Lv." + eq.getLevel());
            } else {
                h.level.setVisibility(View.GONE);
            }

            h.name.setText(item.getName());
            GameAssetIcons.bindItem(requireContext(), h.icon, item);
            h.bg.setBackgroundResource(R.drawable.bg_slot_treasure_fill);
            h.bg.setBackgroundTintList(null);
            Integer borderArgb = item.getRarity() != null ? item.getRarity().getColor() : null;
            h.merchantSlotSquare.setForeground(
                    TreasureStyleDrawable.newSlotStrokeOverlay(requireContext(), borderArgb));

            String stackBadge = stockBadge(listing);
            if (stackBadge == null) {
                h.stock.setVisibility(View.GONE);
            } else {
                h.stock.setVisibility(View.VISIBLE);
                h.stock.setText(stackBadge);
            }
            boolean sold = listing.isSoldOut();
            h.itemView.setAlpha(sold ? 0.42f : 1f);

            h.itemView.setOnClickListener(v -> showMerchantItemMenu(v, listing));
        }

        @Override
        public int getItemCount() {
            return listings.size();
        }

        class Vh extends RecyclerView.ViewHolder {
            final FrameLayout merchantSlotSquare;
            final RelativeLayout bg;
            final ImageView icon;
            final TextView name;
            final TextView level;
            final TextView price;
            final TextView stock;

            Vh(@NonNull View itemView) {
                super(itemView);
                merchantSlotSquare = itemView.findViewById(R.id.merchant_slot_square);
                bg = itemView.findViewById(R.id.bg_item_color);
                icon = itemView.findViewById(R.id.iv_item_icon);
                name = itemView.findViewById(R.id.tv_item_name);
                level = itemView.findViewById(R.id.tv_item_level);
                price = itemView.findViewById(R.id.tv_merchant_price);
                stock = itemView.findViewById(R.id.tv_merchant_stock);
            }
        }
    }

    private void showMerchantItemMenu(View anchor, Offer listing) {
        if (listing.isSoldOut()) {
            showFloatMsg("已售罄");
            return;
        }
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 1, 0, "查看详情");
        menu.getMenu().add(0, 2, 0, "购买");
        menu.setOnMenuItemClickListener(mi -> {
            if (mi.getItemId() == 1) {
                ItemDetailDialog.show(requireContext(), listing.sample);
                return true;
            }
            if (mi.getItemId() == 2) {
                promptPurchase(listing);
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void showFloatMsg(String text) {
        if (!isAdded() || getActivity() == null) return;
        FloatMsgOverlay.showFloatMsg(getActivity(), text);
    }
}
