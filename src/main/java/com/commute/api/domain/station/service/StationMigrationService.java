package com.commute.api.domain.station.service;

import com.commute.api.common.utils.JapaneseConverter;
import com.commute.api.domain.station.dto.HeartRailsStationDto;
import com.commute.api.domain.station.entity.LineStation;
import com.commute.api.domain.station.entity.Prefecture;
import com.commute.api.domain.station.entity.RailLine;
import com.commute.api.domain.station.entity.Station;
import com.commute.api.domain.station.repository.LineStationRepository;
import com.commute.api.domain.station.repository.PrefectureRepository;
import com.commute.api.domain.station.repository.RailLineRepository;
import com.commute.api.domain.station.repository.StationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StationMigrationService {

    private static final double TRANSFER_STATION_RADIUS_KM = 0.5; // 500m 이내면 동일 환승역으로 간주
    private static final double EARTH_RADIUS = 6371.0;


    private final HeartRailsApiClient apiClient;
    private final RailLineRepository railLineRepository;
    private final StationRepository stationRepository;
    private final PrefectureRepository prefectureRepository;
    private final LineStationRepository lineStationRepository;
    private final JapaneseConverter japaneseConverter;


    /**
     * 処理内容を記入する。
     * Write what this method does.
     *
     * @param name 説明 / Description
     * @return 戻り値の説明 / Return value description
     */
    @Transactional
    public void migrateLineToStation() {
        log.info("[MIGRATION_START] Line to Station migration process has started.");
        long startTime = System.currentTimeMillis();
        int newStationCount = 0;
        int lineStationCount = 0;

        try {
            List<RailLine> lineList = railLineRepository.findAll();
            if (lineList.isEmpty()) {
                log.warn("[MIGRATION_WARN] No lines found in DB. Migration aborted.");
                return;
            }

            // 1. 도도부현 전체 미리 캐싱
            Map<String, Prefecture> prefectureMap = prefectureRepository.findAll().stream()
                    .collect(Collectors.toMap(Prefecture::getPrefectureName, Function.identity()));

            // 2. 기존 DB에 저장된 station 캐싱 (동명이역 수용을 위해 List로 관리)
            Map<String, List<Station>> stationCache = new HashMap<>();
            for (Station existingStation : stationRepository.findAll()) {
                String key = buildStationKey(
                        existingStation.getPrefecture().getPrefectureName(),
                        existingStation.getStationName()
                );
                stationCache.computeIfAbsent(key, k -> new ArrayList<>()).add(existingStation);
            }

            // 3. 외부 API 호출 및 저장
            for (RailLine line : lineList) {
                try {
                    List<HeartRailsStationDto.StationInfo> stations = apiClient.getStations(line.getLineName());

                    for (int i = 0; i < stations.size(); i++) {
                        HeartRailsStationDto.StationInfo info = stations.get(i);
                        String normalizedName = normalizeStationName(info.name());
                        String key = buildStationKey(info.prefecture(), normalizedName);

                        // 같은 현 + 같은(유사) 이름의 역 중 500m 이내에 위치한 환승역이 있는지 탐색
                        Station station = findNearbySameNameStation(stationCache.get(key), info.y(), info.x());

                        if (station == null) {
                            Prefecture prefecture = prefectureMap.get(info.prefecture());
                            if (prefecture == null) {
                                log.warn("[MIGRATION_WARN] Prefecture not found: {} for station: {}", info.prefecture(), info.name());
                                continue;
                            }

                            String katakana = japaneseConverter.convertKanjiToKatakana(normalizedName);

                            Station saveStation = new Station();
                            saveStation.setStationName(normalizedName);
                            saveStation.setNameKana(katakana);
                            saveStation.setNameEn(japaneseConverter.convertKatakanaToEn(katakana));
                            saveStation.setLatitude(info.y());
                            saveStation.setLongitude(info.x());
                            saveStation.setIsMajorWorkplace(false);
                            saveStation.setPrefecture(prefecture);

                            station = stationRepository.save(saveStation);
                            stationCache.computeIfAbsent(key, k -> new ArrayList<>()).add(station);
                            newStationCount++;
                        }

                        LineStation lineStation = new LineStation();
                        lineStation.setLine(line);
                        lineStation.setStation(station);
                        lineStation.setSequence(i);

                        lineStationRepository.save(lineStation);
                        lineStationCount++;
                    }

                    // 429 예방
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("[API REQUEST] WAIT ", ie);
                    }

                } catch (Exception e) {
                    log.error("[MIGRATION_ERR] Failed to fetch stations for line: {}. Error: {}", line.getLineName(), e.getMessage());
                    throw new RuntimeException("External API communication failed for line: " + line.getLineName(), e);
                }
            }

            long elapsedTime = System.currentTimeMillis() - startTime;
            log.info("[MIGRATION_COMPLETE] Unique Stations saved: {}, Line-Station mappings saved: {}. Elapsed Time: {}ms",
                    newStationCount, lineStationCount, elapsedTime);

        } catch (Exception e) {
            log.error("[MIGRATION_FAIL] Critical error occurred during station migration: {}", e.getMessage(), e);
            throw new RuntimeException("Station migration failed", e);
        }
    }

    /**
     * 処理内容を記入する。
     * Write what this method does.
     *
     * @param name 説明 / Description
     * @return 戻り値の説明 / Return value description
     */
    private Station findNearbySameNameStation(List<Station> candidates, Number lat, Number lon) {
        if (candidates == null || candidates.isEmpty() || lat == null || lon == null) {
            return null;
        }
        for (Station candidate : candidates) {
            if (candidate.getLatitude() != null && candidate.getLongitude() != null) {
                double distanceKm = calculateHaversineKm(
                        candidate.getLatitude().doubleValue(),
                        candidate.getLongitude().doubleValue(),
                        lat.doubleValue(),
                        lon.doubleValue()
                );
                if (distanceKm <= TRANSFER_STATION_RADIUS_KM) {
                    return candidate;
                }
            }
        }
        return null;
    }

    /**
     * 処理内容を記入する。
     * Write what this method does.
     *
     * @param name 説明 / Description
     * @return 戻り値の説明 / Return value description
     */
    private double calculateHaversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS * c;
    }

    /**
     * 処理内容を記入する。
     * Write what this method does.
     *
     * @param name 説明 / Description
     * @return 戻り値の説明 / Return value description
     */
    private String buildStationKey(String prefectureName, String stationName) {
        return prefectureName + "_" + normalizeStationName(stationName);
    }

    /**
     * 処理内容を記入する。
     * Write what this method does.
     *
     * @param name 説明 / Description
     * @return 戻り値の説明 / Return value description
     */
    public static String normalizeStationName(String name) {
        if (name == null) return null;
        String nfkc = Normalizer.normalize(name.trim(), Normalizer.Form.NFKC);
        return nfkc.replace("ヶ", "ケ")
                .replace("ッ", "ツ");
    }
}