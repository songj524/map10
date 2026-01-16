package com.du.gis_project.service;

import com.du.gis_project.config.GridProperties;
import com.du.gis_project.domain.entity.RiskGrid;
import com.du.gis_project.domain.entity.RiskPoint;
import com.du.gis_project.domain.entity.RiskType;
import com.du.gis_project.repository.RiskGridRepository;
import com.du.gis_project.repository.RiskPointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RiskGridService {

    private final RiskPointRepository riskPointRepository;
    private final RiskGridRepository riskGridRepository;
    private final GridProperties gridProperties;

    private static final double MIN_THRESHOLD = 0.15;

    @Transactional
    public void generateGridRisk() {
        System.out.println("DEBUG sizeMeter = " + gridProperties.getStepMeter());
        System.out.println("DEBUG area = " +
                gridProperties.getArea().getMinLat() + ", " +
                gridProperties.getArea().getMaxLat() + ", " +
                gridProperties.getArea().getMinLng() + ", " +
                gridProperties.getArea().getMaxLng()
        );

        System.out.println("🔥 generateGridRisk 실행");

        riskGridRepository.deleteAll();

        List<RiskPoint> points = riskPointRepository.findAll();
        List<RiskGrid> grids = new ArrayList<>();

        // ===== 설정값 =====
        double minLat = gridProperties.getArea().getMinLat();
        double maxLat = gridProperties.getArea().getMaxLat();
        double minLng = gridProperties.getArea().getMinLng();
        double maxLng = gridProperties.getArea().getMaxLng();
        double stepMeter = gridProperties.getStepMeter(); // 200m

        // ===== meter → degree 변환 =====
        double baseLat = (minLat + maxLat) / 2.0;

        double latStep = stepMeter / 111_000.0;
        double lngStep = stepMeter / (111_000.0 * Math.cos(Math.toRadians(baseLat)));

        System.out.println("latStep = " + latStep + ", lngStep = " + lngStep);

        // ===== 격자 생성 =====
        for (double lat = minLat; lat <= maxLat; lat += latStep) {
            for (double lng = minLng; lng <= maxLng; lng += lngStep) {

                double score = calculateRisk(lat, lng, points);

                if (score < MIN_THRESHOLD) {
                    continue;
                }

                grids.add(RiskGrid.builder()
                        .centerLat(lat)
                        .centerLng(lng)
                        .riskScore(score)
                        .build());
            }
        }

        riskGridRepository.saveAll(grids);
        System.out.println("✅ 격자 위험도 생성 완료: " + grids.size());
    }

    // =====================================================
    // 위험도 계산
    // =====================================================
    private double calculateRisk(double lat, double lng, List<RiskPoint> points) {

        double safety = 0.0;

        double populationRisk = 0.0;
        double minPopDist = Double.MAX_VALUE; // 가장 가까운 동 찾기

        for (RiskPoint p : points) {
            double dist = distanceMeter(lat, lng, p.getLatitude(), p.getLongitude());

            // ---------- 안전 시설 ----------
            if (dist <= 200) {
                switch (p.getType()) {
                    case CCTV -> safety += 0.4;
                    case STREET_LIGHT -> safety += 0.2;
                    case POLICE -> safety += 0.5;
                }
            }

            // ---------- 인구 (동 단위) ----------
            if (p.getType() == RiskType.POPULATION) {
                if (dist < minPopDist) {
                    minPopDist = dist;
                    populationRisk = p.getWeight(); // 해당 동 가중치
                }
            }
        }

        safety = Math.min(safety, 1.0);

        // 최종 위험도
        double risk = (populationRisk * 0.6) + ((1 - safety) * 0.4);
        return Math.min(risk, 1.0);
    }


    // =====================================================
    // 두 좌표 간 거리 (meter)
    // =====================================================
    private double distanceMeter(double lat1, double lng1, double lat2, double lng2) {
        return Math.sqrt(
                Math.pow(lat1 - lat2, 2) +
                        Math.pow(lng1 - lng2, 2)
        ) * 111_000;
    }

    // 인구 제외용
//    @Transactional
//    public void generateGridRiskNoPopulation() {
//
//        riskGridRepository.deleteAll(); // 별도 테이블이면 별도 repo 권장
//
//        List<RiskPoint> points = riskPointRepository.findAll();
//        List<RiskGrid> grids = new ArrayList<>();
//
//        double minLat = gridProperties.getArea().getMinLat();
//        double maxLat = gridProperties.getArea().getMaxLat();
//        double minLng = gridProperties.getArea().getMinLng();
//        double maxLng = gridProperties.getArea().getMaxLng();
//        double stepMeter = gridProperties.getStepMeter();
//
//        double baseLat = (minLat + maxLat) / 2.0;
//        double latStep = stepMeter / 111_000.0;
//        double lngStep = stepMeter / (111_000.0 * Math.cos(Math.toRadians(baseLat)));
//
//        for (double lat = minLat; lat <= maxLat; lat += latStep) {
//            for (double lng = minLng; lng <= maxLng; lng += lngStep) {
//
//                double risk = calculateRiskWithoutPopulation(lat, lng, points);
//
//                // 너무 안전한 곳은 제외 (선택)
//                if (risk < 0.15) continue;
//
//                grids.add(RiskGrid.builder()
//                        .centerLat(lat)
//                        .centerLng(lng)
//                        .riskScore(risk)
//                        .build());
//            }
//        }
//
//        riskGridRepository.saveAll(grids);
//        System.out.println("✅ 인구 제외 격자 위험도 생성 완료: " + grids.size());
//    }
//
//    private double calculateRiskWithoutPopulation(
//            double lat, double lng, List<RiskPoint> points) {
//
//        double risk = 0.0;
//        int count = 0;
//
//        for (RiskPoint p : points) {
//            if (p.getType() == RiskType.POPULATION) continue;
//
//            double dist = distanceMeter(lat, lng, p.getLatitude(), p.getLongitude());
//            if (dist > 200) continue;
//
//            switch (p.getType()) {
//                case CCTV -> risk += 0.2;
//                case STREET_LIGHT -> risk += 0.1;
//                case POLICE -> risk += 0.3;
//            }
//            count++;
//        }
//
//// 시설 없는 격자 제거 (중요)
//        if (count == 0) return 0.0;
//
//// 정규화
//        risk = Math.min(risk / count, 1.0);
//        return risk;
//
//    }
//
}
