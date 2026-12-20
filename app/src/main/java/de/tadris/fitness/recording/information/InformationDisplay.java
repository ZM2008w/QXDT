/*
 * Copyright (c) 2026 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.tadris.fitness.recording.information;

import android.content.Context;

import de.tadris.fitness.Instance;
import de.tadris.fitness.R;
import de.tadris.fitness.data.WorkoutType;
import de.tadris.fitness.data.preferences.RecordingScreenInformationPreferences;
import de.tadris.fitness.data.preferences.UserPreferences;
import de.tadris.fitness.recording.event.AggregatedRecordingValuesEvent;

public class InformationDisplay {

    private final WorkoutType workoutType;
    private final UserPreferences preferences;
    private final InformationManager manager;
    private final Context context;

    public InformationDisplay(WorkoutType workoutType, Context context) {
        this.workoutType = workoutType;
        this.context = context;
        this.preferences = Instance.getInstance(context).userPreferences;
        this.manager = new InformationManager(workoutType, context);
    }

    public DisplaySlot getDisplaySlot(AggregatedRecordingValuesEvent values, int slot) {
        String informationId = null;
        try {
            informationId = preferences.recordingScreenInformationPreferences.getIdOfDisplayedInformation(workoutType.getPreferenceMode(), slot);
        } catch (RecordingScreenInformationPreferences.UnknownModeException e) {
            e.printStackTrace();
            // Should never happen as long as getPreferenceMode() returns "gps", "indoor" or "time_only"
            return new DisplaySlot(slot, "ERR", "ERR", "ERR", "", "ERR");
        }
        RecordingInformation information = manager.getInformationById(informationId);
        if (information != null) {
            String fullTitle = information.getTitle();
            String displayedText = information.getDisplayedText(values);
            String number = displayedText;
            String unit = "";
            if ("pause_duration".equals(information.getId())) {
                // 休息时间卡片上只显示分钟数；点开弹窗仍显示完整的时:分:秒
                number = String.valueOf(values.getPauseDuration() / 1000L / 60L);
            } else {
                int space = displayedText.lastIndexOf(' ');
                if (space > 0 && space < displayedText.length() - 1) {
                    number = displayedText.substring(0, space);
                    unit = displayedText.substring(space + 1);
                }
            }
            return new DisplaySlot(slot, getShortTitle(information), number, fullTitle, unit, displayedText);
        } else {
            return new DisplaySlot(slot, "", "", "", "", "");
        }
    }

    private String getShortTitle(RecordingInformation information) {
        switch (information.getId()) {
            case "currentTime":
                return context.getString(R.string.shortTitleCurrentTime);
            case "pause_duration":
                return context.getString(R.string.shortTitlePauseDuration);
            case "distance":
                return context.getString(R.string.shortTitleDistance);
            case "current_speed":
                return context.getString(R.string.shortTitleCurrentSpeed);
            case "current_pace":
                return context.getString(R.string.shortTitleCurrentPace);
            case "avgSpeedMotion":
                return context.getString(R.string.shortTitleAvgSpeedMotion);
            case "avgSpeedTotal":
                return context.getString(R.string.shortTitleAvgSpeedTotal);
            case "avg_pace":
                return context.getString(R.string.shortTitleAvgPace);
            case "ascent":
                return context.getString(R.string.shortTitleAscent);
            case "current_intensity":
                return context.getString(R.string.shortTitleIntensity);
            case "current_frequency":
                return context.getString(R.string.shortTitleCurrentFrequency);
            case "avg_frequency":
                return context.getString(R.string.shortTitleAvgFrequency);
            case "current_heart_rate":
                return context.getString(R.string.shortTitleHeartRate);
            case "energy_burned":
                return context.getString(R.string.shortTitleBurnedEnergy);
            default:
                return information.getTitle();
        }
    }

    public static class DisplaySlot {

        private final int slot;
        private final String title;
        private final String value;
        private final String fullTitle;
        private final String unit;
        private final String valueWithUnit;

        public DisplaySlot(int slot, String title, String value, String fullTitle, String unit, String valueWithUnit) {
            this.slot = slot;
            this.title = title;
            this.value = value;
            this.fullTitle = fullTitle;
            this.unit = unit;
            this.valueWithUnit = valueWithUnit;
        }

        public int getSlot() {
            return slot;
        }

        public String getTitle() {
            return title;
        }

        public String getValue() {
            return value;
        }

        public String getFullTitle() {
            return fullTitle;
        }

        public String getUnit() {
            return unit;
        }

        public String getValueWithUnit() {
            return valueWithUnit;
        }
    }

}
