-- Теги для исходных заказов, предметные поля КР 2 сохранены.
INSERT INTO order_tag(order_id, tag)
SELECT o.id, CASE d.specialization WHEN 'Веб-дизайн' THEN 'веб' WHEN 'Интерьерный дизайн' THEN 'интерьер' ELSE 'графика' END
FROM design_orders o JOIN designers d ON d.id = o.designer_id
WHERE o.legacy_id IS NOT NULL;
