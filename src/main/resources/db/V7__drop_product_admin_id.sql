-- Migration script: 상품의 등록 관리자(product.admin_id)를 지운다. (#77)
-- Product가 Admin을 참조해 product↔admin 순환이 생겼고, 이 값은 저장만 하고 읽는 곳이 없었다.
-- 누가 등록했는지는 created_by에 username으로 남는다.
-- ddl-auto=update는 컬럼을 지우지 않으므로 직접 실행한다.

-- 순서: 새 코드를 배포한 뒤 실행한다.
--       (먼저 실행하면 이전 코드가 상품 등록 때 admin_id를 넣으려다 실패한다)
--       새 코드는 admin_id를 쓰지 않고, 컬럼은 null을 허용하므로 실행 전까지도 문제없다.

-- Step 0: 확인. admin_id 컬럼과 그 외래 키 이름을 본다. 둘 다 없으면 이미 끝난 것이다.
SHOW COLUMNS FROM product LIKE 'admin_id';
SELECT constraint_name
FROM information_schema.key_column_usage
WHERE table_schema = DATABASE()
  AND table_name = 'product'
  AND column_name = 'admin_id'
  AND referenced_table_name = 'admin';

-- Step 1: 외래 키를 지운다. Hibernate가 만든 이름(FK...)이라 Step 0에서 찾은 이름으로 지운다.
SET @fk = (
    SELECT constraint_name
    FROM information_schema.key_column_usage
    WHERE table_schema = DATABASE()
      AND table_name = 'product'
      AND column_name = 'admin_id'
      AND referenced_table_name = 'admin'
    LIMIT 1
);
SET @sql = IF(@fk IS NULL, 'SELECT 1', CONCAT('ALTER TABLE product DROP FOREIGN KEY ', @fk));
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 2: 컬럼을 지운다. 외래 키와 함께 만들어진 인덱스도 같이 지워진다.
ALTER TABLE product DROP COLUMN admin_id;

-- Step 3: 확인. 아래 결과가 비어 있어야 한다.
SHOW COLUMNS FROM product LIKE 'admin_id';
