package org.alexdev.kepler.game.item.base;

import org.alexdev.kepler.game.item.interactors.InteractionType;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ItemDefinition {
    public static final double DEFAULT_TOP_HEIGHT = 0.001;
    private static final Pattern CREDIT_FURNITURE_SPRITE = Pattern.compile("CF_([1-9][0-9]*)_[A-Za-z][A-Za-z0-9_]*");

    private int id;
    private String sprite;
    private String behaviourData;
    private double topHeight;
    private int length;
    private int width;
    private String colour;
    private List<ItemBehaviour> behaviourList;
    private String name;
    private String description;
    private int[] drinkIds;
    private boolean isRecyclable;
    private boolean isTradable;
    private InteractionType interactionType;

    public ItemDefinition() {
        this.sprite = "";
        this.behaviourData = "";
        this.colour = "";
        this.topHeight = DEFAULT_TOP_HEIGHT;
        this.length = 1;
        this.width = 1;
        this.behaviourList = new ArrayList<>();
        this.interactionType = null;
        this.drinkIds = new int[0];
        this.isTradable = true;
    }

    public ItemDefinition(int id, String sprite, String name, String description, String behaviourData, String interactor, double topHeight, int length, int width, String colour, String drinkIdData, boolean isRecyclable, boolean isTradable) {
        this.id = id;
        this.sprite = sprite;
        this.name = name;
        this.description = description;
        this.behaviourData = behaviourData;
        this.interactionType = InteractionType.valueOf(interactor.toUpperCase());
        this.topHeight = topHeight;
        this.length = length;
        this.width = width;
        this.colour = colour;
        this.isRecyclable = isRecyclable;
        this.isTradable = isTradable;
        this.behaviourList = parseBehaviour(this.behaviourData);
        this.drinkIds = new int[drinkIdData.split(",").length];

        if (drinkIdData.length() > 0) {
            int i = 0;
            for (String data : drinkIdData.split(",")) {
                this.drinkIds[i++] = Integer.parseInt(data);
            }
        }

        // If the item is a gate (checked below) then the top height is set to 0 so the item can be walked in
        if (!this.behaviourList.contains(ItemBehaviour.CAN_SIT_ON_TOP)
                && !this.behaviourList.contains(ItemBehaviour.CAN_LAY_ON_TOP)
                && !this.behaviourList.contains(ItemBehaviour.CAN_STACK_ON_TOP)) {
            this.topHeight = 0;
        }

        // If the top height 0, then make it 0.001 to make it taller than the default room tile, that the
        // furni collision map can be generated.
        if (this.topHeight == 0) {
            this.topHeight = DEFAULT_TOP_HEIGHT;
        }
    }

    /**
     * Parse the behaviour list seperated by comma.
     *
     * @param behaviourData the behaviourData to parse
     * @return the behaviour list
     */
    private static List<ItemBehaviour> parseBehaviour(String behaviourData) {
        List<ItemBehaviour> behaviourList = new ArrayList<>();

        if (behaviourData.length() > 0) {
            for (String behaviourEnum : behaviourData.split(",")) {
                behaviourList.add(ItemBehaviour.valueOf(behaviourEnum.toUpperCase()));
            }
        }

        return behaviourList;
    }

    /**
     * Get if the item has a type of behaviour.
     *
     * @param behaviour the behaviour to check
     * @return true, if successful
     */
    public boolean hasBehaviour(ItemBehaviour behaviour) {
        return this.behaviourList.contains(behaviour);
    }

    /** Credit furniture's face value comes from its definition, never client custom data. */
    public int getRedeemCreditValue() {
        return this.hasBehaviour(ItemBehaviour.REDEEMABLE) ? parseRedeemCreditValue(this.sprite) : 0;
    }

    /** Parse the face value; callers must separately verify REDEEMABLE behaviour. */
    public static int parseRedeemCreditValue(String sprite) {
        if (sprite == null) {
            return 0;
        }

        Matcher matcher = CREDIT_FURNITURE_SPRITE.matcher(sprite);
        if (!matcher.matches()) {
            return 0;
        }

        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    /**
     * Normalise item custom data before it is persisted or serialised in rooms.
     *
     * @param customData the custom data to normalise
     * @return the client-safe room custom data
     */
    public String normaliseCustomData(String customData) {
        int creditValue = this.getRedeemCreditValue();
        if (creditValue > 0) {
            return Integer.toString(creditValue);
        }

        if (customData == null) {
            customData = "";
        }

        if (this.hasBehaviour(ItemBehaviour.GATE) && customData.isBlank()) {
            return "C";
        }

        return customData;
    }

    /**
     * Credit furniture needs its face value for the redeem dialog. Executive Gate's
     * v14 extension uses numeric wire states while gate persistence uses C/O.
     */
    public String getRoomCustomData(String customData) {
        int creditValue = this.getRedeemCreditValue();
        if (creditValue > 0) {
            return Integer.toString(creditValue);
        }

        if (usesNumericGateClientState()) {
            if ("C".equals(customData)) {
                return "1";
            }
            if ("O".equals(customData)) {
                return "2";
            }
        }

        return customData;
    }

    /** Convert the Executive Gate client's state before applying normal gate validation. */
    public String getInteractionCustomData(String customData) {
        if (usesNumericGateClientState()) {
            if ("1".equals(customData)) {
                return "C";
            }
            if ("2".equals(customData)) {
                return "O";
            }
        }

        return customData;
    }

    private boolean usesNumericGateClientState() {
        return "exe_gate".equals(this.sprite) && this.hasBehaviour(ItemBehaviour.GATE);
    }

    /**
     * Get custom data that is safe for the hand strip inventory packet.
     *
     * @param customData the persisted custom data
     * @return the custom data to serialise in the inventory strip
     */
    public String getInventoryCustomData(String customData) {
        if (customData == null) {
            customData = "";
        }

        if (this.hasBehaviour(ItemBehaviour.GATE)) {
            return "";
        }

        return customData;
    }

    /**
     * Add a behaviour to the list.
     *
     * @param behaviour the behaviour to add
     */
    public void addBehaviour(ItemBehaviour behaviour) {
        if (this.behaviourList.contains(behaviour)) {
            return;
        }

        this.behaviourList.add(behaviour);
    }

    /**
     * Remove a behaviour from the list.
     *
     * @param behaviour the behaviour to remove
     */
    public void removeBehaviour(ItemBehaviour behaviour) {
        this.behaviourList.remove(behaviour);
    }

    /**
     * Create the catalogue icon through using the special sprite id.
     *
     * @param specialSpriteId the special sprite id
     * @return the catalogue icon
     */
    public String getIcon(int specialSpriteId) {
        String icon = "";

        icon += this.sprite;

        if (specialSpriteId > 0) {
            icon += " " + specialSpriteId;
        }

        return icon;
    }

    /**
     * Get external text key by definition.
     *
     * @param specialSpriteId the special sprite id
     * @return the external text key
     */
    private String getExternalTextKey(int specialSpriteId) {
        String key = "";

        if (specialSpriteId == 0) {
            if (this.hasBehaviour(ItemBehaviour.WALL_ITEM)) {
                key = "wallitem";
            } else {
                key = "furni";
            }

            key += "_";
        }

        key += this.sprite;

        if (specialSpriteId > 0) {
            key += ("_" + specialSpriteId);
        }

        return key;
    }

    public int getId() {
        return id;
    }

    public String getSprite() {
        return sprite;
    }

    public void setSprite(String sprite) {
        this.sprite = sprite;
    }

    public double getTopHeight() {
        return topHeight;
    }

    public double getPositiveTopHeight() {
        if (this.topHeight < 0) {
            return DEFAULT_TOP_HEIGHT;
        }

        return topHeight;
    }

    public int getLength() {
        return length;
    }

    public int getWidth() {
        return width;
    }

    public String getColour() {
        return colour;
    }

    public void setTopHeight(double topHeight) {
        this.topHeight = topHeight;
    }

    public String getBehaviourData() {
        return behaviourData;
    }

    public void setLength(int length) {
        this.length = length;
    }

    public void setWidth(int width) {
        this.width = width;
    }

    public List<ItemBehaviour> getBehaviourList() {
        return behaviourList;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }
    public int[] getDrinkIds() {
        return drinkIds;
    }

    public InteractionType getInteractionType() {
        return interactionType;
    }

    public void setInteractionType(InteractionType interactionType) {
        this.interactionType = interactionType;
    }

    public boolean isRecyclable() {
        return isRecyclable;
    }

    public void setRecyclable(boolean recyclable) {
        isRecyclable = recyclable;
    }

    public boolean isTradable() {
        return isTradable;
    }

    public void setTradable(boolean tradable) {
        isTradable = tradable;
    }
}
